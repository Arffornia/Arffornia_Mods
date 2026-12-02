package fr.thegostsniperfr.arffornia.machine.accelerator;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * The formed Injector of a Particle Accelerator (spec 022). Breaking any block of it frees its pylons and forgets its
 * ring; it never holds a chunk loaded.
 */
public class InjectorBlock extends MultiblockMasterBlock {
    public static final MapCodec<InjectorBlock> CODEC = simpleCodec(InjectorBlock::new);

    public InjectorBlock(Properties properties) {
        super(properties);
    }

    public InjectorBlock() {
        this(Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.METAL)
                .noOcclusion().pushReaction(PushReaction.BLOCK).lightLevel(state -> 9));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof InjectorBlockEntity injector) {
            injector.ringRemoved(serverLevel);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** A redstone signal stops the run cleanly and keeps it from starting. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, movedByPiston);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof InjectorBlockEntity injector) {
            injector.setStopSignal(level.hasNeighborSignal(pos));
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InjectorBlockEntity(pos, state);
    }
}
