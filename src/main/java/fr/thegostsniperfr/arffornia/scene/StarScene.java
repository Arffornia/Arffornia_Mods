package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import fr.thegostsniperfr.arffornia.star.StarState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Spike: the star over the station, seen from a small player base and from a hill (scenes {@code star:<set>}). */
final class StarScene {
    private static final int[] STATES = {1, 12, 36, 60};
    private static final long DAY = 3500;
    private static final long DUSK = 12700;
    private static final long NIGHT = 18000;
    private static final int TEAMS = 5;

    private StarScene() {
    }

    static List<Shot> build(MinecraftServer server, ServerLevel level, ServerPlayer player, String set) {
        int startedAt = server.getTickCount();
        Predicate<MinecraftServer> placed = ZoneScene.build(server, level, "arffornia:station").getFirst().ready();
        BlockPos station = level.getSharedSpawnPos();
        Predicate<MinecraftServer> settled = s -> placed.test(s) && s.getTickCount() - startedAt > 500;
        BlockPos base = base(level, player, flattest(level, station));
        Vec3 baseEye = Vec3.atBottomCenterOf(base).add(0, 2.7, 0);
        Vec3 hillEye = hill(level, station, base);
        List<Shot> shots = new ArrayList<>();
        switch (set) {
            case "look" -> {
                for (int pieces : STATES) {
                    for (long time : new long[] {DAY, DUSK, NIGHT}) {
                        String when = time == DAY ? "day" : time == DUSK ? "dusk" : "night";
                        shots.add(shot("base_" + when + "_" + pieces, baseEye, settled, at(pieces, time, 0), 1));
                        shots.add(shot("hill_" + when + "_" + pieces, hillEye, settled, at(pieces, time, 0), 1));
                    }
                }
            }
            case "quick" -> {
                for (int pieces : STATES) {
                    shots.add(shot("base_night_" + pieces, baseEye, settled, at(pieces, NIGHT, 0), 1));
                }
                shots.add(shot("base_dusk_60", baseEye, settled, at(60, DUSK, 0), 1));
                shots.add(shot("base_day_60", baseEye, settled, at(60, DAY, 0), 1));
                shots.add(shot("hill_day_36", hillEye, settled, at(36, DAY, 0), 1));
                shots.add(shot("hill_night_60", hillEye, settled, at(60, NIGHT, 0), 1));
            }
            case "extra" -> {
                shots.add(shot("rain_day_60", baseEye, settled, at(60, DAY, 1), 1));
                shots.add(shot("rain_night_60", baseEye, settled, at(60, NIGHT, 1), 1));
                shots.add(shot("thunder_night_60", baseEye, settled, at(60, NIGHT, 2), 1));
                shots.add(shot("clear_night_60_off", hillEye, settled, at(60, NIGHT, 0), 1));
                shots.add(shot("evening_a_24", baseEye, settled, at(24, NIGHT, 0), 1));
                shots.add(shot("evening_b_25", baseEye, settled, at(25, NIGHT, 0), 1));
                shots.add(shot("scope_night_36_scope", baseEye, settled, at(36, NIGHT, 0), 1));
            }
            case "compat" -> {
                shots.add(shot("base_night_60", baseEye, settled, at(60, NIGHT, 0), 1));
                shots.add(shot("base_day_60", baseEye, settled, at(60, DAY, 0), 1));
                shots.add(shot("base_dusk_36", baseEye, settled, at(36, DUSK, 0), 1));
                shots.add(shot("rain_night_60", baseEye, settled, at(60, NIGHT, 1), 1));
                timed(shots, baseEye, settled, 3);
            }
            case "motion" -> {
                shots.add(shot("lift_25_lift", baseEye, settled, at(25, NIGHT, 0), 60));
                shots.add(shot("turn_60", baseEye, settled, at(60, NIGHT, 0), 60));
            }
            case "perf" -> timed(shots, baseEye, settled, 4);
            default -> throw new IllegalArgumentException("Unknown star set " + set);
        }
        return shots;
    }

    /** The same view without the star, with it, with its last picture kept, and with the pass timers; the order turns each round. */
    private static void timed(List<Shot> shots, Vec3 eye, Predicate<MinecraftServer> ready, int rounds) {
        shots.add(shot("paired" + Shot.FPS_SUFFIX, eye, ready, at(60, NIGHT, 0), 1));
        List<String> variants = List.of("off", "on", "still", "timed");
        for (int round = 0; round < rounds; round++) {
            for (int i = 0; i < variants.size(); i++) {
                String variant = variants.get((i + round) % variants.size());
                shots.add(shot("night_" + variant + (round + 1) + Shot.FPS_SUFFIX, eye, ready, at(60, NIGHT, 0), 1));
            }
        }
    }

    private static Shot shot(String name, Vec3 eye, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> setup, int frames) {
        Vec3 look = name.startsWith("scope") ? new Vec3(10, 68, -100) : name.startsWith("hill") ? new Vec3(-6, 34, -100) : new Vec3(1, 46, -100);
        // The game tells clients about rain only while its level moves, so a shot waits for the change to finish.
        float rain = name.startsWith("rain") || name.startsWith("thunder") ? 1 : 0;
        float thunder = name.startsWith("thunder") ? 1 : 0;
        Predicate<MinecraftServer> weathered = server -> ready.test(server)
                && server.overworld().getRainLevel(1) == rain && server.overworld().getThunderLevel(1) == rain * thunder;
        return new Shot(name, eye, eye.add(look), Optional.empty(), weathered, setup, false, frames);
    }

    private static Consumer<MinecraftServer> at(int pieces, long time, int weather) {
        return server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(time);
            level.setWeatherParameters(weather == 0 ? 1_000_000 : 0, weather == 0 ? 0 : 1_000_000, weather > 0, weather > 1);
            StarState.get(server).set(server, pieces, TEAMS);
        };
    }

    /** The least hilly yard south-east of the station. */
    private static BlockPos flattest(ServerLevel level, BlockPos station) {
        BlockPos best = null;
        int bestRelief = Integer.MAX_VALUE;
        for (int dx = 50; dx <= 110; dx += 12) {
            for (int dz = 95; dz <= 170; dz += 15) {
                BlockPos spot = ground(level, station.getX() + dx, station.getZ() + dz);
                int relief = 0;
                for (int x = -30; x <= 30; x += 10) {
                    for (int z = -70; z <= 0; z += 10) {
                        BlockPos near = ground(level, spot.getX() + x, spot.getZ() + z);
                        relief += Math.abs(near.getY() - spot.getY()) + (level.getFluidState(near.below()).isEmpty() ? 0 : 4);
                    }
                }
                if (relief < bestRelief) {
                    bestRelief = relief;
                    best = spot;
                }
            }
        }
        return best;
    }

    private static BlockPos ground(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    /** A levelled yard north of the camera: a lit cabin, a working Smelter and a finished Space Elevator. */
    private static BlockPos base(ServerLevel level, ServerPlayer player, BlockPos camera) {
        int y = camera.getY() - 1;
        for (int x = -46; x <= 46; x++) {
            for (int z = -64; z <= 8; z++) {
                BlockPos column = new BlockPos(camera.getX() + x, y, camera.getZ() + z);
                level.getChunk(column);
                for (int up = 1; up < 40; up++) {
                    if (!level.getBlockState(column.above(up)).isAir()) {
                        level.setBlock(column.above(up), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                boolean path = Math.abs(x) <= 1 && z > -30;
                level.setBlock(column, (path ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK).defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int down = 1; down < 12; down++) {
                    level.setBlock(column.below(down), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        cabin(level, camera.offset(-19, 0, -24));
        for (int z : new int[] {-9, -18, -27}) {
            lamp(level, camera.offset(-3, 0, z));
        }
        SceneBuilder.registerSmelterRecipe(level.getServer());
        SceneBuilder.smelter(level, player, camera.offset(8, 0, -14), "star_base", true);
        ElevatorScene.place(level, player, camera.offset(27, 0, -42), ElevatorPhases.LAST);
        return camera;
    }

    private static void lamp(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Blocks.SPRUCE_FENCE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos.above(), Blocks.SPRUCE_FENCE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos.above(2), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static void cabin(ServerLevel level, BlockPos corner) {
        int width = 9;
        int depth = 7;
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                level.setBlock(corner.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
                boolean wall = x == 0 || z == 0 || x == width - 1 || z == depth - 1;
                boolean post = (x == 0 || x == width - 1) && (z == 0 || z == depth - 1);
                for (int y = 0; y < 4 && wall; y++) {
                    boolean window = y == 1 || y == 2;
                    BlockState state = post ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState()
                            : window && (x + z) % 3 != 0 ? Blocks.GLASS.defaultBlockState()
                            : y == 0 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState();
                    level.setBlock(corner.offset(x, y, z), state, Block.UPDATE_ALL);
                }
            }
        }
        level.setBlock(corner.offset(4, 3, 3), Blocks.GLOWSTONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(corner.offset(4, 0, 3), Blocks.CRAFTING_TABLE.defaultBlockState(), Block.UPDATE_ALL);
        for (int z = -1; z <= depth; z++) {
            int rise = Math.min(z + 1, depth - z);
            for (int x = -1; x <= width; x++) {
                for (int fill = 0; fill < rise && (x == 0 || x == width - 1); fill++) {
                    level.setBlock(corner.offset(x, 4 + fill, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
                }
                level.setBlock(corner.offset(x, 4 + rise, z), z + 1 == depth - z ? Blocks.DARK_OAK_SLAB.defaultBlockState()
                        : Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, z + 1 < depth - z ? Direction.SOUTH : Direction.NORTH), Block.UPDATE_ALL);
            }
        }
    }

    /** The highest ground south of the station that still has it, and the base, in render distance. */
    private static Vec3 hill(ServerLevel level, BlockPos station, BlockPos base) {
        BlockPos best = null;
        for (int x = -200; x <= 200; x += 20) {
            for (int z = 60; z <= 210; z += 15) {
                BlockPos spot = ground(level, station.getX() + x, station.getZ() + z);
                boolean clear = Math.abs(spot.getX() - base.getX()) > 60 || Math.abs(spot.getZ() - base.getZ()) > 60;
                if (clear && (best == null || spot.getY() > best.getY())) {
                    best = spot;
                }
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(best.offset(-16, 0, -30), best.offset(16, 30, 10))) {
            if (level.getBlockState(pos).is(BlockTags.LOGS) || level.getBlockState(pos).is(BlockTags.LEAVES)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        return Vec3.atBottomCenterOf(best).add(0, 3, 0);
    }
}
