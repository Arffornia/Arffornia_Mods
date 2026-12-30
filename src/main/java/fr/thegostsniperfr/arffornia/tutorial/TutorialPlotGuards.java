package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.TutorialConfig;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvents;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.List;
import java.util.Optional;

/**
 * The rules of the tutorial dimension (spec 023 The tutorial space): only session members get in, nobody leaves but
 * through the engine, nothing leaves a plot (no drops, no ender chest, no teleport command), only editable blocks
 * are placed, each where its step asks, no mobs, no damage but {@code /kill}. Operators in creative or spectator are let through, to author and debug plots.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TutorialPlotGuards {
    private TutorialPlotGuards() {
    }

    static boolean isAuthor(Player player) {
        return player.hasPermissions(2) && (player.isCreative() || player.isSpectator());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTravel(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        boolean entering = event.getDimension() == TutorialDimension.LEVEL;
        boolean leaving = TutorialDimension.isIn(entity) && !entering;
        if (!entering && !leaving) {
            return;
        }
        if (!(entity instanceof ServerPlayer player)) {
            event.setCanceled(entering);
            return;
        }
        if (PlotAllocator.isSanctioned(player.getUUID()) || isAuthor(player)) {
            return;
        }
        if (entering || player.getData(ModAttachments.TUTORIALS).savedInventory().isPresent()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCommand(CommandEvent event) {
        if (!(event.getParseResults().getContext().getSource().getEntity() instanceof ServerPlayer player)
                || !TutorialDimension.isIn(player) || player.hasPermissions(2) || event.getParseResults().getContext().getNodes().isEmpty()) {
            return;
        }
        String root = event.getParseResults().getContext().getNodes().getFirst().getNode().getName();
        if (TutorialConfig.BLOCKED_COMMANDS.get().contains(root)) {
            event.setCanceled(true);
            player.sendSystemMessage(RocketIsland.isOn(player)
                    ? ServerLang.translatable("chat.arffornia.island.command_blocked", "/" + root, "/" + RocketIsland.COMMAND).withStyle(ChatFormatting.RED)
                    : Component.translatable("chat.arffornia.tutorial.command_blocked", "/" + root).withStyle(ChatFormatting.RED));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (TutorialDimension.isIn(event.getEntity()) && !isAuthor(event.getEntity())
                && event.getLevel().getBlockState(event.getPos()).getBlock() instanceof EnderChestBlock) {
            event.setCanceled(true);
        }
    }

    /** The island's launch post belongs to nobody, so its screen has nothing to say to a visitor. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseIsland(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && RocketIsland.isOn(player) && !isAuthor(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onToss(ItemTossEvent event) {
        if (TutorialDimension.isIn(event.getPlayer()) && !isAuthor(event.getPlayer())) {
            event.setCanceled(true);
            // add, not placeItemBackInInventory: with a full inventory that drops again and re-enters this handler.
            ItemStack stack = event.getEntity().getItem();
            event.getPlayer().getInventory().add(stack);
            if (!stack.isEmpty() && event.getPlayer() instanceof ServerPlayer player && holdsOwnInventory(player)) {
                LootStash.add(player, List.of(stack));
                LootStash.tellWhatNeedsRoom(player);
            }
        }
    }

    /** While their inventory is saved, what they hold is the plot's, and the stash would take it home. */
    private static boolean holdsOwnInventory(ServerPlayer player) {
        return player.getData(ModAttachments.TUTORIALS).savedInventory().filter(SavedInventory::hasItems).isEmpty();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrops(LivingDropsEvent event) {
        if (TutorialDimension.isIn(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        if (TutorialDimension.isIn(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer && TutorialDimension.isIn(event.getEntity())
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (TutorialDimension.is(event.getPlayer().level()) && !isAuthor(event.getPlayer())
                && !(editable(event.getState()) && asksToBreak(event.getPlayer()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() != null && TutorialDimension.isIn(event.getEntity())
                && !(event.getEntity() instanceof Player player && isAuthor(player))
                && (!editable(event.getPlacedBlock()) || event.getEntity() instanceof ServerPlayer visitor && RocketIsland.isOn(visitor))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlaceElsewhere(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !TutorialDimension.isIn(player) || isAuthor(player)) {
            return;
        }
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID());
        List<BlockPos> asked = session.map(playing -> piecePlaces(playing, event.getPlacedBlock())).orElse(List.of());
        if (!asked.isEmpty() && !asked.contains(event.getPos())) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("chat.arffornia.tutorial.place_where_it_glows").withStyle(ChatFormatting.YELLOW), true);
        } else if (!asked.isEmpty() && !facesAsAsked(session.get(), event.getPlacedBlock())) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("chat.arffornia.tutorial.point_where_it_feeds").withStyle(ChatFormatting.YELLOW), true);
        }
    }

    /** Where the tutorial's steps ask for this block; empty when they name no place for it. */
    private static List<BlockPos> piecePlaces(TutorialSession session, BlockState placed) {
        String block = BuiltInRegistries.BLOCK.getKey(placed.getBlock()).toString();
        return session.def().steps().stream().map(TutorialStep::completeWhen).filter(when -> when.args().has("pos") && block.equals(when.args().get("block").getAsString()))
                .flatMap(when -> when.requiredPos(session.origin()).stream()).toList();
    }

    /** A hopper that points nowhere looks right and feeds nothing, so a step that names a {@code facing} refuses the others. */
    private static boolean facesAsAsked(TutorialSession session, BlockState placed) {
        String block = BuiltInRegistries.BLOCK.getKey(placed.getBlock()).toString();
        List<String> facings = session.def().steps().stream().map(step -> step.completeWhen().args())
                .filter(args -> args.has("facing") && block.equals(args.get("block").getAsString())).map(args -> args.get("facing").getAsString()).toList();
        return facings.isEmpty() || facings.contains(TriggerEvents.facing(placed));
    }

    /** Tar poured on the deck would be lost and leave the lesson without any: a full bucket only empties into a machine. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPour(PlayerInteractEvent.RightClickItem event) {
        if (TutorialDimension.isIn(event.getEntity()) && !isAuthor(event.getEntity())
                && event.getItemStack().getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY) {
            event.setCanceled(true);
        }
    }

    /** Only a tutorial that teaches breaking lets a player break: elsewhere a later step needs every block standing. */
    private static boolean asksToBreak(Player player) {
        return Tutorials.sessionOf(player.getUUID()).map(session -> session.def().steps().stream()
                .anyMatch(step -> "break_block".equals(step.completeWhen().trigger()))).orElse(false);
    }

    private static boolean editable(BlockState state) {
        return state.is(TutorialDimension.EDITABLE);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoinLevel(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof Mob && TutorialDimension.is(event.getLevel())) {
            event.setCanceled(true);
        }
    }

    /** A player who died in a plot (a {@code /kill}) respawns home with their inventory. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getData(ModAttachments.TUTORIALS).savedInventory().isPresent()) {
            if (Tutorials.sessionOf(player.getUUID()).filter(session -> session.def().space().isInstanced()).isPresent()) {
                Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
            }
            // Out of the room already, maybe with a tutorial of the world begun since: the save still waits.
            if (player.getData(ModAttachments.TUTORIALS).savedInventory().isPresent()) {
                PlotAllocator.restore(player, true);
            }
            // A respawn is no change of dimension for the game.
            TutorialFriends.cameHome(player);
        }
    }
}
