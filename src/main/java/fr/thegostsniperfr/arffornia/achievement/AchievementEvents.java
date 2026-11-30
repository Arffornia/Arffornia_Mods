package fr.thegostsniperfr.arffornia.achievement;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.command.achievement.AchievementsCommand;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Map;

/** Vanilla events that feed the achievement engine (spec 024 triggers), and its lifecycle. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class AchievementEvents {
    private static final ResourceLocation ADVENTURING_TIME = ResourceLocation.withDefaultNamespace("adventure/adventuring_time");

    private AchievementEvents() {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        AchievementsClient client = ProgressionBackends.isFake()
                ? new InMemoryAchievementsClient()
                : new HttpAchievementsClient(ArfforniaApiService.getInstance().http(), Arffornia.LOGGER);
        Achievements.start(event.getServer(), client);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        AchievementsCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Achievements.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Achievements.onJoin(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Achievements.onLeave(player);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Achievements.fire(player, TriggerEvent.of("place_block",
                    Map.of("block", BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock()).toString())).at(Achievements.pos(event.getPos())));
        }
    }

    @SubscribeEvent
    public static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getCrafting().isEmpty()) {
            Achievements.fire(player, TriggerEvent.of("item_crafted",
                    Map.of("item", BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()).toString())).withAmount(event.getCrafting().getCount()));
        }
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer player && !event.getOriginalStack().isEmpty()) {
            int picked = event.getOriginalStack().getCount() - event.getCurrentStack().getCount();
            if (picked > 0) {
                Achievements.fire(player, TriggerEvent.of("item_obtained",
                        Map.of("item", BuiltInRegistries.ITEM.getKey(event.getOriginalStack().getItem()).toString())).withAmount(picked));
            }
        }
    }

    /** Last, so a death another mod cancelled (a totem, a revive) never counts. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String damageType = event.getSource().typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
            Achievements.fire(player, TriggerEvent.of("player_died", Map.of("damage_type", damageType)).at(Achievements.pos(player.blockPosition())));
        } else if (event.getSource().getEntity() instanceof ServerPlayer killer && Achievements.listens("entity_killed")) {
            Achievements.fire(killer, TriggerEvent.of("entity_killed",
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
                && ADVENTURING_TIME.equals(event.getAdvancement().id()) && Achievements.listens("biomes_explored")) {
            int discovered = 0;
            for (String ignored : event.getAdvancementProgress().getCompletedCriteria()) {
                discovered++;
            }
            Achievements.fire(player, TriggerEvent.of("biomes_explored", Map.of("value", discovered)));
        }
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Achievements.fire(player, TriggerEvent.of("advancement_earned", Map.of("advancement", event.getAdvancement().id().toString())));
        }
    }
}
