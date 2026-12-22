package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * A block placed in a structure where items or energy go in or out. Inert until the structure is formed. Its front looks
 * at the player who placed it; that is only its look, a structure accepts a port turned any way.
 */
public class PortBlock extends DirectionalBlock {
    private final PortKind kind;

    public PortBlock(PortKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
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

    public PortKind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return simpleCodec(properties -> new PortBlock(kind, properties));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FrontShape.of(state.getValue(FACING));
    }
}
