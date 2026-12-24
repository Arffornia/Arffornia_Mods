package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A block placed in a structure where items or energy go in or out. Inert until the structure is formed. Its front looks
 * at the player who placed it, on a side no full block covers, and is the side that works ({@link PortMouth}). A structure
 * accepts it turned any way and turns it outwards when it forms.
 */
public class PortBlock extends DirectionalBlock implements PortMouth {
    static final List<Direction> FRONT_FIRST = List.of(Direction.NORTH, Direction.WEST, Direction.EAST, Direction.SOUTH, Direction.UP, Direction.DOWN);

    /** Flames, rollers and drip move. Never set in the world: a placed port is still, and only the renderer of a formed machine asks for it. */
    public static final BooleanProperty WORKING = BooleanProperty.create("working");

    private final PortKind kind;

    public PortBlock(PortKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WORKING, false).setValue(EVERY_SIDE, true));
    }

    private static volatile Map<PortKind, Block> byKind;

    /** The port block of {@code kind}, for holograms. */
    public static Block of(PortKind kind) {
        if (byKind == null) {
            Map<PortKind, Block> map = new EnumMap<>(PortKind.class);
            BuiltInRegistries.BLOCK.stream().filter(PortBlock.class::isInstance).map(PortBlock.class::cast)
                    .forEach(port -> map.putIfAbsent(port.kind(), port));
            byKind = map;
        }
        return byKind.get(kind);
    }

    public static BlockState of(PortKind kind, Direction front) {
        return facing(of(kind).defaultBlockState(), front);
    }

    private static BlockState facing(BlockState state, Direction front) {
        return state.setValue(FACING, front).setValue(EVERY_SIDE, false);
    }

    @Override
    public Direction mouth(BlockState state) {
        return state.getValue(FACING);
    }

    @Override
    public BlockState turned(BlockState state, Direction side) {
        return facing(state, side);
    }

    /** The same structure, front to the north, with each port turned to a side that leads out of it: the one it has if it can, else the front. */
    public static List<BlockPlacement> turnedOutwards(List<BlockPlacement> structure) {
        List<BlockPos> taken = structure.stream().filter(block -> !block.state().isAir()).map(BlockPlacement::pos).toList();
        return structure.stream().map(block -> !(block.state().getBlock() instanceof PortBlock) ? block
                : Stream.concat(Stream.of(block.state().getValue(FACING)), FRONT_FIRST.stream()).filter(side -> leadsOut(taken, block.pos(), side)).findFirst()
                .map(side -> new BlockPlacement(block.pos(), facing(block.state(), side))).orElse(block)).toList();
    }

    /** Whether the structure has nothing ahead of {@code from}: a hollow one has free places that lead nowhere. */
    static boolean leadsOut(List<BlockPos> taken, BlockPos from, Direction side) {
        return taken.stream().noneMatch(pos -> {
            int ahead = pos.subtract(from).get(side.getAxis()) * side.getAxisDirection().getStep();
            return ahead > 0 && pos.equals(from.relative(side, ahead));
        });
    }

    public PortKind kind() {
        return kind;
    }

    /** A use of this port by hand once its structure is formed, on both sides; passing it on opens the machine's menu. */
    public ItemInteractionResult useFormed(ItemStack stack, MultiblockPartBlockEntity part, Player player) {
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return simpleCodec(properties -> new PortBlock(kind, properties));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WORKING, EVERY_SIDE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Player player = context.getPlayer();
        List<Direction> towardsPlayer = Arrays.stream(player == null ? context.getNearestLookingDirections() : Direction.orderedByNearest(player))
                .map(Direction::getOpposite).collect(Collectors.toList());
        // A wall goes up layer by layer: the free top of a port is covered next, its side is not.
        if (towardsPlayer.get(1).getAxis().isVertical()) {
            Collections.swap(towardsPlayer, 1, 2);
        }
        return facing(defaultBlockState(), towardsPlayer.stream().filter(side -> !isCovered(context, side)).findFirst().orElse(towardsPlayer.getFirst()));
    }

    /** From an angle a player looks along a wall more than at it: the nearest side is then the next block of the wall. */
    private static boolean isCovered(BlockPlaceContext context, Direction side) {
        BlockPos next = context.getClickedPos().relative(side);
        return context.getLevel().getBlockState(next).isFaceSturdy(context.getLevel(), next, side.getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FrontShape.of(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }
}
