package fr.thegostsniperfr.arffornia.trigger;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.mixin.ItemEntityAccessor;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Vanilla events published on the {@link TriggerBus} (spec 023 and 024 triggers). */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TriggerEvents {
    private static final ResourceLocation ADVENTURING_TIME = ResourceLocation.withDefaultNamespace("adventure/adventuring_time");

    private static final long DUSK = 11_800, DAWN = 22_000;
    private static final int NIGHT_CHECK_TICKS = 100;

    private TriggerEvents() {
    }

    private static String block(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    /** Where the block points, a hopper's spout included; empty for a block without a front. */
    public static String facing(BlockState state) {
        return Stream.of(BlockStateProperties.FACING, BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.FACING_HOPPER)
                .filter(state::hasProperty).findFirst().map(property -> state.getValue(property).getSerializedName()).orElse("");
    }

    /** From dusk until monsters stop coming out: the sun is still up when it starts, so there is time to act. */
    static boolean isNight(long dayTime) {
        long hour = Math.floorMod(dayTime, 24_000L);
        return hour >= DUSK && hour < DAWN;
    }

    /** {@code night} comes again and again until morning, for a player who only comes home in the middle of it: it is no trigger for a counter. */
    @SubscribeEvent
    public static void onNight(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % NIGHT_CHECK_TICKS != 0 || !TriggerBus.listens("night")) {
            return;
        }
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) {
            ServerLevel level = player.serverLevel();
            if (level.dimension() == Level.OVERWORLD && level.getDifficulty() != Difficulty.PEACEFUL && player.gameMode.isSurvival() && isNight(level.getDayTime())) {
                TriggerBus.fire(player, TriggerEvent.of("night"));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
            TriggerBus.fire(player, TriggerEvent.of("place_block",
                    Map.of("block", block(event.getPlacedBlock()), "facing", facing(event.getPlacedBlock()))).at(event.getPos()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.isCanceled() && event.getPlayer() instanceof ServerPlayer player && TriggerBus.listens("break_block")) {
            TriggerBus.fire(player, TriggerEvent.of("break_block", Map.of("block", block(event.getState()))).at(event.getPos()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInteract(PlayerInteractEvent.RightClickBlock event) {
        if (!event.isCanceled() && event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player
                && TriggerBus.listens("interact_block")) {
            TriggerBus.fire(player, TriggerEvent.of("interact_block", Map.of("block", block(player.level().getBlockState(event.getPos())))).at(event.getPos()));
        }
    }

    @SubscribeEvent
    public static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getCrafting().isEmpty()) {
            TriggerBus.fire(player, TriggerEvent.of("item_crafted",
                    Map.of("item", BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()).toString())).withAmount(event.getCrafting().getCount()));
        }
    }

    /** Vanilla forgets who dropped a stack that no longer fits in the inventory. */
    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        event.getEntity().setThrower(event.getPlayer());
    }

    /** Nor does it say whose death left a stack. */
    @SubscribeEvent
    public static void onDeathDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            event.getDrops().forEach(item -> item.setThrower(player));
        }
    }

    /**
     * A stack a player let go of counts for nobody, or it would count at every pickup. A dropper, a broken container or
     * a merge with a fresh stack still hides where it came from: {@code item_obtained} is no trigger for a counter.
     */
    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer player && !event.getOriginalStack().isEmpty() && ((ItemEntityAccessor) event.getItemEntity()).arffornia$thrower() == null) {
            int picked = event.getOriginalStack().getCount() - event.getCurrentStack().getCount();
            if (picked > 0) {
                TriggerBus.fire(player, TriggerEvent.of("item_obtained",
                        Map.of("item", BuiltInRegistries.ITEM.getKey(event.getOriginalStack().getItem()).toString())).withAmount(picked));
            }
        }
    }

    /** Last, so a death another mod cancelled (a totem, a revive) never counts. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String damageType = event.getSource().typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
            TriggerBus.fire(player, TriggerEvent.of("player_died", Map.of("damage_type", damageType)).at(player.blockPosition()));
        } else if (event.getSource().getEntity() instanceof ServerPlayer killer && TriggerBus.listens("entity_killed")) {
            TriggerBus.fire(killer, TriggerEvent.of("entity_killed",
                    Map.of("entity", BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).toString())));
        }
    }

    /**
     * {@code biomes_explored}: vanilla already tracks each overworld biome a player enters in the Adventuring Time
     * advancement, so its criteria count is the number of biomes discovered, with no scanning of ours.
     */
    @SubscribeEvent
    public static void onAdvancementProgress(AdvancementEvent.AdvancementProgressEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getProgressType() == AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                && ADVENTURING_TIME.equals(event.getAdvancement().id()) && TriggerBus.listens("biomes_explored")) {
            TriggerBus.fire(player, TriggerEvent.of("biomes_explored", Map.of("value", countOf(event.getAdvancementProgress()))));
        }
    }

    /** The overworld biomes the player already discovered. */
    public static int biomesExplored(ServerPlayer player) {
        AdvancementHolder advancement = player.server.getAdvancements().get(ADVENTURING_TIME);
        return advancement == null ? 0 : countOf(player.getAdvancements().getOrStartProgress(advancement));
    }

    private static int countOf(AdvancementProgress progress) {
        int completed = 0;
        for (String ignored : progress.getCompletedCriteria()) {
            completed++;
        }
        return completed;
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TriggerBus.fire(player, TriggerEvent.of("advancement_earned", Map.of("advancement", event.getAdvancement().id().toString())));
        }
    }
}
