package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.launch.LaunchLook;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The live launch ({@code make scene SCENE=launch}) on real terrain: each look, far and from beside a built Elevator, by
 * day and by night, stopped at a few ages, then rain and dusk, the card, and timed views. The shot's name tells the
 * client what to pin: {@link #frame}.
 */
public final class LaunchScene {
    public static final String NAME = "launch";
    private static final String PREFIX = "launch_";
    private static final int SEARCH = 1024;
    private static final int SEARCH_STEP = 64;
    private static final int NEAR_BLOCKS = 70;
    private static final int[] AHEAD = {48, 96, 160, 224};
    private static final double[] AGES = {2, 5, 8, 11, 16, 24};
    private static final int FPS_ROUNDS = 3;

    private static BlockPos elevator = BlockPos.ZERO;

    /** What a shot shows: a look (none for the empty reference), its age, from near or far, with the card or not. */
    public record Frame(Optional<LaunchLook> look, double seconds, Optional<BlockPos> elevator, boolean card) {
    }

    private LaunchScene() {
    }

    static List<Shot> build(MinecraftServer server, ServerLevel level, ServerPlayer player) {
        BlockPos ground = openView(level);
        Vec3 far = Vec3.atBottomCenterOf(ground).add(0, 1.7, 0);
        elevator = buildElevator(level, player, ground.offset(600, 0, 0));
        BlockPos beside = onGround(level, elevator.getX() + 14, elevator.getZ() + NEAR_BLOCKS);
        Vec3 near = Vec3.atBottomCenterOf(beside).add(0, 1.7, 0);
        List<Shot> shots = new ArrayList<>();
        for (LaunchLook look : LaunchLook.values()) {
            for (String light : List.of("day", "night")) {
                for (double age : AGES) {
                    if (age <= lastAge(look)) {
                        shots.add(shot(look, light, "far", age, far, level));
                        shots.add(shot(look, light, "near", age, near, level));
                    }
                }
            }
            for (String light : List.of("dusk", "rain")) {
                shots.add(shot(look, light, "far", 8, far, level));
            }
        }
        shots.add(new Shot(PREFIX + "card_day_far_080", far, far.add(0, 22, -60), Optional.empty(), s -> true, time("day"), true));
        for (int round = 1; round <= FPS_ROUNDS; round++) {
            shots.add(new Shot(PREFIX + "none" + round + "_day_far_000" + Shot.FPS_SUFFIX, far, far.add(0, 30, -60), Optional.empty(), s -> true, time("day"), false));
            shots.add(timed("capsule", round, "130", far));
            shots.add(timed("cable", round, "080", far));
            shots.add(timed("streak", round, "065", far));
        }
        String only = System.getProperty("arffornia.scene.launch", "");
        return shots.stream().filter(shot -> shot.name().matches(".*(" + only + ").*")).toList();
    }

    /** Read from the shot's name: {@code launch_<look>_<light>_<far|near>_<tenths of a second>}. */
    public static Optional<Frame> frame(Shot shot) {
        if (!shot.name().startsWith(PREFIX)) {
            return Optional.empty();
        }
        String[] parts = shot.name().split("_");
        boolean card = parts[1].equals("card");
        String look = card ? "capsule" : parts[1].replaceAll("[0-9]", "");
        return Optional.of(new Frame(look.equals("none") ? Optional.empty() : Optional.of(LaunchLook.valueOf(look.toUpperCase(Locale.ROOT))),
                Integer.parseInt(parts[4]) / 10.0, parts[3].equals("near") ? Optional.of(elevator) : Optional.empty(), card));
    }

    private static double lastAge(LaunchLook look) {
        return look == LaunchLook.CAPSULE ? 24 : 16;
    }

    private static Shot timed(String look, int round, String age, Vec3 eye) {
        return new Shot(PREFIX + look + round + "_day_far_" + age + Shot.FPS_SUFFIX, eye, eye.add(0, 30, -60), Optional.empty(), s -> true, time("day"), false);
    }

    /** The camera follows the climb the way a player would, but only between shots. */
    private static Shot shot(LaunchLook look, String light, String place, double age, Vec3 eye, ServerLevel level) {
        double pitch = Math.toRadians(age <= 2 ? 16 : age <= 5 ? 26 : 36);
        double dx = place.equals("near") ? elevator.getX() + 0.5 - eye.x : 0;
        Vec3 target = eye.add(new Vec3(dx, 0, -NEAR_BLOCKS).normalize().scale(Math.cos(pitch) * 60)).add(0, Math.sin(pitch) * 60, 0);
        return new Shot(String.format(Locale.ROOT, "%s%s_%s_%s_%03d", PREFIX, look.getSerializedName(), light, place, Math.round(age * 10)),
                eye, target, Optional.empty(), s -> true, time(light), false);
    }

    private static Consumer<MinecraftServer> time(String light) {
        return server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(switch (light) {
                case "night" -> 18000;
                case "dusk" -> 12700;
                default -> 4000;
            });
            boolean rain = light.equals("rain");
            level.setWeatherParameters(rain ? 0 : 1_000_000, rain ? 1_000_000 : 0, rain, false);
        };
    }

    private static BlockPos buildElevator(ServerLevel level, ServerPlayer player, BlockPos near) {
        BlockPos at = onGround(level, near.getX(), near.getZ());
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-12, -3, -4), at.offset(12, 62, 24))) {
            level.setBlock(pos, (pos.getY() < at.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        ElevatorScene.place(level, player, at, ElevatorPhases.LAST);
        return at;
    }

    /** Dry temperate ground that looks north over lower land. */
    private static BlockPos openView(ServerLevel level) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState random = level.getChunkSource().randomState();
        BlockPos best = BlockPos.ZERO;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int x = -SEARCH; x <= SEARCH; x += SEARCH_STEP) {
            for (int z = -SEARCH; z <= SEARCH; z += SEARCH_STEP) {
                Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(64), QuartPos.fromBlock(z), random.sampler());
                int here = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
                String name = biome.unwrapKey().map(key -> key.location().getPath()).orElse("");
                if (!(name.contains("plains") || name.contains("meadow")) || here < generator.getSeaLevel() + 4) {
                    continue;
                }
                int highest = 0;
                for (int ahead : AHEAD) {
                    highest = Math.max(highest, generator.getBaseHeight(x, z - ahead, Heightmap.Types.WORLD_SURFACE_WG, level, random));
                }
                // A low skyline with some relief: a flat sea horizon says nothing about hiding behind hills.
                double score = -Math.abs(highest - here - 6);
                if (score > bestScore) {
                    bestScore = score;
                    best = new BlockPos(x, here, z);
                }
            }
        }
        return onGround(level, best.getX(), best.getZ());
    }

    private static BlockPos onGround(ServerLevel level, int x, int z) {
        // An unloaded chunk answers with the bottom of the world.
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }
}
