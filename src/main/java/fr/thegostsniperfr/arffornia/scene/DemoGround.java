package fr.thegostsniperfr.arffornia.scene;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** A clearing in a generated landscape, level enough for the biggest site, its edge eased into the ground around. */
final class DemoGround {
    private static final int EDGE = 14, HEADROOM = 70;

    private DemoGround() {
    }

    /** Levels {@code halfWide} blocks to each side and {@code halfDeep} along {@code front}, around {@code centre}, whose y is the first free one. */
    static void level(ServerLevel level, BlockPos centre, Direction front, int halfWide, int halfDeep) {
        for (int aside = -halfWide - EDGE; aside <= halfWide + EDGE; aside++) {
            for (int ahead = -halfDeep - EDGE; ahead <= halfDeep + EDGE; ahead++) {
                double out = Math.hypot(Math.max(0, Math.abs(aside) - halfWide), Math.max(0, Math.abs(ahead) - halfDeep));
                if (out < EDGE) {
                    BlockPos column = centre.relative(front.getClockWise(), aside).relative(front, ahead);
                    double kept = out / EDGE;
                    int ground = groundAt(level, column), eased = (int) Math.round(centre.getY() - 1 + (ground - centre.getY() + 1) * kept * kept * (3 - 2 * kept));
                    // Water keeps its own shore.
                    if (level.getFluidState(column.atY(ground + 1)).isEmpty() || out == 0) {
                        shape(level, column, ground, eased, out < EDGE / 2.0);
                    }
                }
            }
        }
    }

    private static int groundAt(ServerLevel level, BlockPos column) {
        level.getChunk(column);
        BlockPos.MutableBlockPos at = column.mutable().setY(level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()));
        while (!isGround(level.getBlockState(at))) {
            at.move(Direction.DOWN);
        }
        return at.getY();
    }

    private static boolean isGround(BlockState state) {
        return state.isSolid() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.canBeReplaced();
    }

    private static void shape(ServerLevel level, BlockPos column, int ground, int wanted, boolean isCleared) {
        for (int y = Math.max(ground, wanted) + HEADROOM; y > wanted; y--) {
            BlockPos at = column.atY(y);
            BlockState state = level.getBlockState(at);
            if (!state.isAir() && (isCleared || y <= ground)) {
                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        for (int y = ground; y <= wanted; y++) {
            level.setBlock(column.atY(y), (y == wanted ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        if (ground > wanted) {
            level.setBlock(column.atY(wanted), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
