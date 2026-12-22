package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An empty space holding only the given blocks, so a shape can be asked about a structure that stands in no world. */
public final class PlanGrid implements BlockGetter {
    private static final int HALF_HEIGHT = 1024;

    private final Map<BlockPos, BlockState> blocks = new HashMap<>();

    public PlanGrid(List<BlockPlacement> placements) {
        placements.forEach(placement -> blocks.put(placement.pos().immutable(), placement.state()));
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public int getHeight() {
        return 2 * HALF_HEIGHT;
    }

    @Override
    public int getMinBuildHeight() {
        return -HALF_HEIGHT;
    }
}
