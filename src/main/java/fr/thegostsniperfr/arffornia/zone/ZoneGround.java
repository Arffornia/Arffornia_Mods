package fr.thegostsniperfr.arffornia.zone;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Seats a zone in the terrain it is placed on, which is unknown until then: reads the ground around the zone first
 * ({@link #survey}), clears the footprint before the tiles go in ({@link #clear}), then fills under the footprint down
 * to the ground and grades the blend ring with natural blocks ({@link #settle}). Steep steps become rock, gentle ones
 * keep the terrain's own top block with moss and coarse dirt near the build.
 */
public final class ZoneGround {
    private static final int TREE_LIMIT = 4096;
    private static final int UPDATE = Block.UPDATE_CLIENTS;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState[] ROCK = {
            Blocks.STONE.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.STONE.defaultBlockState(),
            Blocks.TUFF.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), Blocks.STONE.defaultBlockState()};

    private final BlockPos corner;
    private final int[] top;
    private final BlockState[] natural;
    private final GroundPlan plan;

    public record Report(int filled, int graded) {
    }

    private ZoneGround(BlockPos corner, int[] top, BlockState[] natural, GroundPlan plan) {
        this.corner = corner;
        this.top = top;
        this.natural = natural;
        this.plan = plan;
    }

    /** Reads the terrain under and around the zone; every chunk of the zone and its ring must be loaded. */
    public static ZoneGround survey(ServerLevel level, ZoneManifest.Ground ground, BlockPos origin) {
        int margin = ground.blend();
        int sz = ground.surface().length;
        int sx = ground.surface()[0].length;
        int width = sx + 2 * margin;
        int depth = sz + 2 * margin;
        BlockPos corner = origin.offset(-margin, 0, -margin);
        int[] terrain = new int[width * depth];
        int[] top = new int[width * depth];
        BlockState[] natural = new BlockState[width * depth];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int j = 0; j < depth; j++) {
            for (int i = 0; i < width; i++) {
                int x = corner.getX() + i;
                int z = corner.getZ() + j;
                int highest = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                while (y > level.getMinBuildHeight() && !isGround(level.getBlockState(pos.set(x, y, z)))) {
                    y--;
                }
                int index = j * width + i;
                terrain[index] = y;
                top[index] = Math.max(highest, y + 1);
                natural[index] = level.getBlockState(pos.set(x, y, z));
            }
        }
        int[][] surface = new int[sz][sx];
        for (int z = 0; z < sz; z++) {
            for (int x = 0; x < sx; x++) {
                int rel = ground.surface()[z][x];
                surface[z][x] = rel == GroundPlan.OUTSIDE ? GroundPlan.OUTSIDE : origin.getY() + rel;
            }
        }
        return new ZoneGround(corner, top, natural, GroundPlan.of(surface, margin, terrain));
    }

    private static boolean isGround(BlockState state) {
        return !state.isAir() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)
                && (state.blocksMotion() || !state.getFluidState().isEmpty());
    }

    /** Empties the footprint from the zone's bottom up to the old terrain top, trees whose trunk stood there included. */
    public int clear(ServerLevel level, int bottom) {
        int cleared = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int j = 0; j < plan.depth(); j++) {
            for (int i = 0; i < plan.width(); i++) {
                if (!plan.footprint(i, j)) {
                    continue;
                }
                int x = corner.getX() + i;
                int z = corner.getZ() + j;
                for (int y = bottom; y < top[j * plan.width() + i]; y++) {
                    cleared += remove(level, pos.set(x, y, z));
                }
            }
        }
        return cleared;
    }

    /** Fills under the footprint down to the terrain and grades the ring; call once the tiles are placed. */
    public Report settle(ServerLevel level, int bottom) {
        int filled = 0;
        int graded = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int j = 0; j < plan.depth(); j++) {
            for (int i = 0; i < plan.width(); i++) {
                int x = corner.getX() + i;
                int z = corner.getZ() + j;
                int terrain = plan.terrain(i, j);
                if (plan.footprint(i, j)) {
                    boolean edge = plan.edge(i, j);
                    for (int y = terrain + 1; y < bottom; y++) {
                        BlockState fill = bottom - y <= 2 ? Blocks.DIRT.defaultBlockState() : edge ? rock(x, y, z) : Blocks.STONE.defaultBlockState();
                        level.setBlock(pos.set(x, y, z), fill, UPDATE);
                        filled++;
                    }
                    continue;
                }
                if (!plan.ring(i, j)) {
                    continue;
                }
                graded++;
                int ground = plan.ground(i, j);
                boolean steep = plan.steepness(i, j) >= GroundPlan.CLIFF;
                for (int y = ground + 1; y < Math.max(top[j * plan.width() + i], terrain + 1); y++) {
                    remove(level, pos.set(x, y, z));
                }
                for (int y = terrain + 1; y < ground; y++) {
                    BlockState fill = steep || ground - y > 3 ? rock(x, y, z) : Blocks.DIRT.defaultBlockState();
                    level.setBlock(pos.set(x, y, z), fill, UPDATE);
                }
                level.setBlock(pos.set(x, ground, z), steep ? rock(x, ground, z) : surface(i, j, x, z), UPDATE);
                if (!steep && Math.floorMod(GroundPlan.hash(x * 3 + 1, z * 5 + 2), 100) < 18
                        && level.getBlockState(pos.set(x, ground, z)).is(Blocks.GRASS_BLOCK)) {
                    level.setBlock(pos.set(x, ground + 1, z), Blocks.SHORT_GRASS.defaultBlockState(), UPDATE);
                }
            }
        }
        return new Report(filled, graded);
    }

    private BlockState surface(int i, int j, int x, int z) {
        BlockState own = natural[j * plan.width() + i];
        BlockState base = own.is(BlockTags.DIRT) || own.is(BlockTags.SAND) ? own : Blocks.GRASS_BLOCK.defaultBlockState();
        if (base.hasProperty(SnowyDirtBlock.SNOWY)) {
            base = base.setValue(SnowyDirtBlock.SNOWY, false);
        }
        float near = 1 - plan.distance(i, j) / (plan.margin() + 1);
        int roll = Math.floorMod(GroundPlan.hash(x, z), 100);
        if (roll < 22 * near) {
            return Blocks.MOSS_BLOCK.defaultBlockState();
        }
        if (roll > 100 - 20 * near) {
            return Blocks.COARSE_DIRT.defaultBlockState();
        }
        return base;
    }

    private static BlockState rock(int x, int y, int z) {
        return ROCK[Math.floorMod(GroundPlan.hash(x * 7 + y, z * 13 - y), ROCK.length)];
    }

    private static int remove(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return 0;
        }
        if (state.is(BlockTags.LOGS)) {
            return fell(level, pos.immutable());
        }
        level.setBlock(pos, AIR, UPDATE);
        return 1;
    }

    /** Removes the whole tree a log belongs to, so no canopy floats over the cleared ground. */
    private static int fell(ServerLevel level, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        int removed = 0;
        while (!queue.isEmpty() && removed < TREE_LIMIT) {
            BlockPos pos = queue.poll();
            BlockState state = level.getBlockState(pos);
            boolean log = state.is(BlockTags.LOGS);
            boolean leaves = state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
            if (!log && !leaves && !state.is(Blocks.VINE) && !state.is(Blocks.COCOA)) {
                continue;
            }
            level.setBlock(pos, AIR, UPDATE);
            removed++;
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (Math.abs(next.getX() - start.getX()) <= 8 && Math.abs(next.getZ() - start.getZ()) <= 8
                        && next.getY() >= start.getY() && seen.add(next.immutable())) {
                    queue.add(next.immutable());
                }
            }
        }
        return removed;
    }
}
