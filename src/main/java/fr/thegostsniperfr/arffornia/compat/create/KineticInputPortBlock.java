package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import fr.thegostsniperfr.arffornia.multiblock.FrontShape;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Spec 028 kinetic input port: a drive block for the Assembler, the Smelter and the Alloy Furnace kilns. A Create shaft
 * at either end of its axis powers the machine's crafts at {@link fr.thegostsniperfr.arffornia.machine.KineticDrive#MIN_RPM}
 * or more. Its gear is on the front. It stays this block in the formed structure, so the shaft stays connected.
 */
public class KineticInputPortBlock extends DirectionalKineticBlock implements IBE<KineticInputPortBlockEntity> {
    public KineticInputPortBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FrontShape.of(state.getValue(FACING));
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
