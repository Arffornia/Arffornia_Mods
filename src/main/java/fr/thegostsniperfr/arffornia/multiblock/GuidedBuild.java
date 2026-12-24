package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Builds an unformed structure from the player's inventory, one block for each use of its controller. There is no packet:
 * the use of the controller is vanilla's, and each block goes through the placement of its own item, so the claims, the
 * spawn protection and every other mod answer as if the player had placed it by hand.
 */
public final class GuidedBuild {
    /** A held key uses a block every 200 ms. */
    private static final long COOLDOWN_MS = 100;
    /** Vanilla's margin for a block the player already uses. */
    private static final double REACH_MARGIN = 1;
    /** A structure is larger than the reach of a player, but one use never builds farther than this. */
    public static final double MAX_DISTANCE = 64;
    private static final int NAMED_KINDS = 3;
    private static final Set<String> FRONT = Set.of("facing", "axis", "reversed");

    public enum Outcome { PLACED, TOO_FAST, TOO_FAR, LACKING, IN_THE_WAY, FORBIDDEN, NOTHING_TO_PLACE }

    private GuidedBuild() {
    }

    /** Whether a use of the controller at {@code pos} builds: with an empty hand, or a block of its plan other than a controller of its own. A Wrench in either hand keeps its own action. */
    public static boolean takesUse(Level level, BlockPos pos, Player player) {
        if (player.isHolding(ModItems.WRENCH.get())) {
            return false;
        }
        BlockPos trigger = Multiblocks.planTrigger(level, pos);
        Optional<MultiblockDefinition> definition = MultiblockDefinitions.forTrigger(level, level.getBlockState(trigger).getBlock());
        if (definition.isEmpty()) {
            return false;
        }
        if (player.getMainHandItem().getItem() instanceof BlockItem held) {
            return held.getBlock() != definition.get().trigger() && MultiblockPlan.of(definition.get()).accepted().contains(held.getBlock());
        }
        return !(player.getOffhandItem().getItem() instanceof BlockItem);
    }

    /** What a use of the controller does, at most once per {@link #COOLDOWN_MS}; tells the player when nothing could be placed. */
    public static Outcome use(ServerLevel level, BlockPos pos, ServerPlayer player) {
        return ServerPayloadChecks.allowRequest(player, "guided_build", COOLDOWN_MS) ? placeNext(level, pos, player) : Outcome.TOO_FAST;
    }

    /** Places one block of the lowest layer that has free places. */
    public static Outcome placeNext(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (player.isSpectator() || !player.canInteractWithBlock(pos, REACH_MARGIN)) {
            return Outcome.TOO_FAR;
        }
        BlockPos trigger = Multiblocks.planTrigger(level, pos);
        Optional<MultiblockDefinition> found = MultiblockDefinitions.forTrigger(level, level.getBlockState(trigger).getBlock());
        if (found.isEmpty()) {
            return Outcome.NOTHING_TO_PLACE;
        }
        MultiblockDefinition definition = found.get();
        BlockGetter loaded = new LoadedBlocks(level);
        Direction front = Multiblocks.planFacing(loaded.getBlockState(trigger));
        BuildProgress progress = BuildProgress.of(loaded, trigger, definition.shape().missing(loaded, trigger, front), MultiblockPlan.of(definition));
        if (progress.buried() > 0 || progress.next().isEmpty() || definition.shape().match(loaded, trigger).isPresent()) {
            Multiblocks.explain(level, pos, player);
            return Outcome.NOTHING_TO_PLACE;
        }
        return place(level, player, definition, trigger, progress.ordered(front));
    }

    private record Supply(BlockPlacement place, int slot) {
    }

    private static Outcome place(ServerLevel level, ServerPlayer player, MultiblockDefinition definition, BlockPos trigger, List<BlockPlacement> layer) {
        int selected = player.getInventory().selected;
        List<Supply> supplied = layer.stream()
                .map(place -> new Supply(place, BuildStep.slot(player.getInventory(),
                        definition.shape().choice(place.state(), place.pos().getY() - trigger.getY()).candidates(place.state().getBlock()))))
                .filter(supply -> supply.slot() != BuildStep.NOWHERE)
                .sorted(Comparator.comparing(supply -> supply.slot() != selected)).toList();
        if (supplied.isEmpty()) {
            say(player, Component.translatable("chat.arffornia.multiblock.build.lacking", names(layer)));
            return Outcome.LACKING;
        }
        for (Supply supply : supplied) {
            BlockPos pos = supply.place().pos();
            if (!mayReach(level, player, pos)) {
                say(player, Component.translatable("chat.arffornia.multiblock.build.forbidden"));
                return Outcome.FORBIDDEN;
            }
            ItemStack stack = player.getInventory().getItem(supply.slot());
            BlockState planned = MachineSheet.inPlaceOf(supply.place().state(), ((BlockItem) stack.getItem()).getBlock());
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            BlockPlaceContext context = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, stack, hit);
            // a place that refuses this block would send it to the one above
            if (!context.replacingClickedOnBlock() || !level.isUnobstructed(planned, pos, CollisionContext.of(player))) {
                continue;
            }
            if (!stack.useOn(context).consumesAction()) {
                say(player, Component.translatable("chat.arffornia.multiblock.build.forbidden"));
                return Outcome.FORBIDDEN;
            }
            turn(level, pos, planned);
            SoundType sound = planned.getSoundType(level, pos, player);
            // the placement leaves out the player who places, whose own game plays it as a rule
            player.playNotifySound(sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
            player.displayClientMessage(Multiblocks.status(new LoadedBlocks(level), trigger, definition), true);
            return Outcome.PLACED;
        }
        say(player, Component.translatable("chat.arffornia.multiblock.build.in_the_way"));
        return Outcome.IN_THE_WAY;
    }

    private static boolean mayReach(ServerLevel level, ServerPlayer player, BlockPos pos) {
        return level.isLoaded(pos) && !level.isOutsideBuildHeight(pos) && pos.closerToCenterThan(player.position(), MAX_DISTANCE) && level.mayInteract(player, pos);
    }

    /** The item turned the block towards the player: its front goes where the plan has it, and what its neighbours decided stays. */
    private static void turn(ServerLevel level, BlockPos pos, BlockState planned) {
        BlockState placed = level.getBlockState(pos);
        if (!placed.is(planned.getBlock())) {
            return;
        }
        BlockState turned = placed;
        for (Property<?> property : planned.getProperties()) {
            if (FRONT.contains(property.getName())) {
                turned = with(turned, planned, property);
            }
        }
        if (turned != placed) {
            level.setBlock(pos, turned, Block.UPDATE_ALL);
        }
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, BlockState from, Property<T> property) {
        return state.setValue(property, from.getValue(property));
    }

    private static Component names(List<BlockPlacement> places) {
        Map<Block, Integer> counts = new LinkedHashMap<>();
        places.forEach(place -> counts.merge(place.state().getBlock(), 1, Integer::sum));
        Component names = ComponentUtils.formatList(counts.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed()).limit(NAMED_KINDS).toList(),
                kind -> Component.translatable("chat.arffornia.multiblock.build.kind", kind.getValue(), kind.getKey().getName()));
        return counts.size() <= NAMED_KINDS ? names : Component.translatable("chat.arffornia.multiblock.build.more", names);
    }

    private static void say(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.YELLOW), true);
    }
}
