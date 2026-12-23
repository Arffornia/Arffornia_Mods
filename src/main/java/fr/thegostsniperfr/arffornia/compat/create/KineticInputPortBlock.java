package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import fr.thegostsniperfr.arffornia.multiblock.FrontShape;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;

/**
 * Spec 028 kinetic input port: a drive block for the Assembler, the Smelter and the Alloy Furnace kilns. A Create shaft
 * at either end of its axis powers the machine's crafts at {@link fr.thegostsniperfr.arffornia.machine.KineticDrive#MIN_RPM}
 * or more. It stays this block in the formed structure, so the shaft stays connected.
 */
public class KineticInputPortBlock extends RotatedPillarKineticBlock implements IBE<KineticInputPortBlockEntity> {
    /** Beside {@code axis} rather than a facing in its place: a port saved before it had a front keeps its axis, so its shaft. */
    public static final BooleanProperty REVERSED = BooleanProperty.create("reversed");

    public KineticInputPortBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(REVERSED, false));
    }

    /** The side the gear is on; a shaft connects there and at the back. */
    public static Direction front(BlockState state) {
        return Direction.get(state.getValue(REVERSED) ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE, state.getValue(AXIS));
    }

    public static BlockState withFront(BlockState state, Direction front) {
        return state.setValue(AXIS, front.getAxis()).setValue(REVERSED, front.getAxisDirection() == Direction.AxisDirection.NEGATIVE);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(REVERSED));
    }

    /** Create picks the axis, to meet a shaft already there; the front is the end of it nearest to the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        Direction.Axis axis = state.getValue(AXIS);
        return Arrays.stream(context.getNearestLookingDirections()).filter(look -> look.getAxis() == axis).findFirst()
                .map(look -> withFront(state, look.getOpposite())).orElse(state);
    }

    @Override
    public BlockState getRotatedBlockState(BlockState state, Direction targetedFace) {
        Direction front = front(state);
        return withFront(state, front.getAxis() == targetedFace.getAxis() ? front.getOpposite() : front.getClockWise(targetedFace.getAxis()));
    }

    /** Create's own would take the port out of a formed machine, and the machine apart with it. */
    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        if (Multiblocks.isLoosePart(context.getLevel(), context.getClickedPos())) {
            return super.onSneakWrenched(state, context);
        }
        if (context.getPlayer() != null) {
            Multiblocks.explainFormed(context.getPlayer());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return withFront(state, rotation.rotate(front(state)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return withFront(state, mirror.mirror(front(state)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FrontShape.of(front(state));
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(AXIS);
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.getValue(AXIS);
    }

    @Override
    public Class<KineticInputPortBlockEntity> getBlockEntityClass() {
        return KineticInputPortBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends KineticInputPortBlockEntity> getBlockEntityType() {
        return CreateCompat.KINETIC_INPUT_PORT_BE.get();
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        BlockPos master = !state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof KineticInputPortBlockEntity port
                ? port.structure() : null;
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (master != null && !level.isClientSide()) {
            Multiblocks.partRemoved(level, pos, master);
        }
    }
}
