package fr.thegostsniperfr.arffornia.rocket;

import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The blocks of a world as {@link ClearShot} asks about them. */
public final class LevelLand implements ClearShot.Land {
    /** Chunks this side of the game has, by chunk position. */
    public interface Chunks {
        boolean has(int chunkX, int chunkZ);
    }

    private static final double WHOLE = 0.99;

    private final BlockGetter level;
    private final Chunks chunks;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    public LevelLand(BlockGetter level, Chunks chunks) {
        this.level = level;
        this.chunks = chunks;
    }

    /** A wall of blocks, a floor or a treetop hides the rocket; a chain, a fence, a lantern or a window does not. */
    @Override
    public boolean hides(int x, int y, int z) {
        BlockState state = level.getBlockState(at.set(x, y, z));
        if (state.isAir() || isOfSite(state)) {
            return false;
        }
        if (state.getBlock() instanceof LeavesBlock || !state.getFluidState().isEmpty()) {
            return true;
        }
        VoxelShape shape = state.getCollisionShape(level, at);
        if (!state.canOcclude() || shape.isEmpty()) {
            return false;
        }
        AABB box = shape.bounds();
        return (box.getXsize() > WHOLE ? 1 : 0) + (box.getYsize() > WHOLE ? 1 : 0) + (box.getZsize() > WHOLE ? 1 : 0) >= 2;
    }

    @Override
    public boolean fills(int x, int y, int z) {
        BlockState state = level.getBlockState(at.set(x, y, z));
        return !state.isAir() && (isOfSite(state) || !state.getFluidState().isEmpty() || !state.getCollisionShape(level, at).isEmpty());
    }

    @Override
    public boolean isOfSite(int x, int y, int z) {
        return isOfSite(level.getBlockState(at.set(x, y, z)));
    }

    @Override
    public boolean isKnown(int x, int z) {
        return chunks.has(x >> 4, z >> 4);
    }

    private static boolean isOfSite(BlockState state) {
        return state.getBlock() instanceof SpaceElevatorPartBlock || state.getBlock() instanceof SpaceElevator;
    }
}
