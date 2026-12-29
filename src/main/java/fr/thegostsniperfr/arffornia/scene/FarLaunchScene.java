package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.rocket.FarView;
import fr.thegostsniperfr.arffornia.rocket.LaunchNews;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketShow.Size;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.ToIntFunction;

/**
 * A launch on real terrain seen by a player whose client does not have the site ({@code make scene SCENE=rocket_far
 * SCENE_RENDER_DISTANCE=10}): each distance by day and by night, then the line of text for a player who looks elsewhere.
 */
public final class FarLaunchScene {
    public static final String NAME = "rocket_far";
    private static final BlockPos SPOT = new BlockPos(-368, 0, -148);
    private static final int DAY = 4000, NIGHT = 18000, LEVEL = 2, DIRECTIONS = 32, GENERATED = 4;
    /** The client says it drew everything before it has any land. */
    private static final int LAND_TICKS = 120, WITH_SITE = 110;
    private static final int[] DISTANCES = {200, 500, FarView.RANGE - 10};
    /** Seconds after the lift-off, and how high to look in degrees at each distance. */
    private static final double[] AFTER = {1.5, 4, 7};

    private FarLaunchScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player) {
        BlockPos spot = ground(level, SPOT);
        DemoGround.level(level, spot, Direction.SOUTH, 30, 30);
        BlockPos post = spot.offset(0, 0, 9);
        ElevatorScene.place(level, player, post, Direction.SOUTH, ElevatorPhases.LAST);
        SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) level.getBlockEntity(post);
        elevator.resize(LEVEL);
        level.setChunkForced(post.getX() >> 4, post.getZ() >> 4, true);
        RocketMotion.Timing timing = Size.GOAL.grade().at(LEVEL);
        List<Shot> shots = new ArrayList<>();
        for (int distance : DISTANCES) {
            Vec3 eye = openView(level, spot, distance);
            for (int time : new int[] {DAY, NIGHT}) {
                for (double after : AFTER) {
                    double height = 21 + 3 * after * after + 0.9 * after * after * after;
                    Vec3 target = new Vec3(spot.getX(), eye.y + Math.min(height * 0.6, distance * 0.7), spot.getZ());
                    shots.add(shot(elevator, String.format(Locale.ROOT, "far_%04d_%s_%02.0f_full", distance, time == DAY ? "day" : "night", after * 10), eye, target, time, RocketShow.held(Size.GOAL, LEVEL, timing.liftoff + after), false));
                }
            }
        }
        Vec3 eye = openView(level, spot, DISTANCES[1]), ahead = new Vec3(spot.getX() - eye.x, 0, spot.getZ() - eye.z);
        shots.add(shot(elevator, "far_hint_left_full", eye, eye.add(-ahead.z, 0, ahead.x), DAY, RocketShow.held(Size.GOAL, LEVEL, 2), true));
        shots.add(shot(elevator, "far_hint_behind_full", eye, eye.subtract(ahead), DAY, RocketShow.held(Size.GOAL, LEVEL, 2), true));
        double liftoff = Size.ORDINARY.grade().at(0).liftoff;
        shots.add(shot(elevator, "far_0500_smallest_day_full", eye, new Vec3(spot.getX(), eye.y + 70, spot.getZ()), DAY, RocketShow.held(Size.ORDINARY, 0, liftoff + 4), false));
        // The client has the site here: its own scene and no second rocket.
        Vec3 beside = openView(level, spot, WITH_SITE);
        shots.add(shot(elevator, "far_0110_with_site_day_full", beside, new Vec3(spot.getX(), beside.y + 45, spot.getZ()), DAY, RocketShow.held(Size.GOAL, LEVEL, timing.liftoff + 3), false));
        return shots;
    }

    private static Shot shot(SpaceElevatorBlockEntity elevator, String name, Vec3 eye, Vec3 target, int time, RocketShow show, boolean gui) {
        AtomicLong since = new AtomicLong(Long.MAX_VALUE);
        return new Shot(RocketScene.PREFIX + name, eye, target, Optional.empty(), server -> server.overworld().getGameTime() - since.get() > LAND_TICKS, server -> {
            ServerLevel level = server.overworld();
            since.set(level.getGameTime());
            level.setDayTime(time);
            // The packet goes to who is there when the rocket leaves.
            server.getPlayerList().getPlayers().getFirst().teleportTo(level, eye.x, eye.y, eye.z, 0, 0);
            elevator.pad().setShow(show);
            elevator.flightChanged();
            // The game never tells of a held flight, and a picture needs one.
            LaunchNews.send(level, elevator, show);
        }, gui);
    }

    private record Stand(BlockPos at, Vec3 way) {
    }

    /** Dry ground {@code distance} blocks from the site with the lowest skyline towards it. */
    private static Vec3 openView(ServerLevel level, BlockPos site, int distance) {
        Map<Stand, Double> bare = new HashMap<>();
        for (int i = 0; i < DIRECTIONS; i++) {
            double angle = Math.PI * 2 * i / DIRECTIONS;
            Vec3 way = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            BlockPos at = BlockPos.containing(site.getX() - way.x * distance, 0, site.getZ() - way.z * distance);
            BlockPos stand = at.atY(land(level, at));
            if (stand.getY() > level.getSeaLevel()) {
                bare.put(new Stand(stand, way), skyline(stand, way, 150, there -> land(level, there)));
            }
        }
        // The noise knows no trees: only the few best places are generated to look at theirs.
        Stand best = bare.keySet().stream().sorted(Comparator.comparingDouble(bare::get)).limit(GENERATED)
                .min(Comparator.comparingDouble(stand -> skyline(ground(level, stand.at()), stand.way(), 60, there -> {
                    level.getChunk(there);
                    return level.getHeight(Heightmap.Types.MOTION_BLOCKING, there.getX(), there.getZ());
                }))).orElseThrow(() -> new IllegalStateException("no dry ground " + distance + " blocks from the site"));
        return Vec3.atBottomCenterOf(ground(level, best.at())).add(0, 1.62, 0);
    }

    private static double skyline(BlockPos at, Vec3 way, int until, ToIntFunction<BlockPos> height) {
        double skyline = 0;
        for (int ahead = 6; ahead < until; ahead += 6) {
            skyline = Math.max(skyline, (height.applyAsInt(BlockPos.containing(at.getX() + way.x * ahead, 0, at.getZ() + way.z * ahead)) - at.getY() - 1.6) / ahead);
        }
        return skyline;
    }

    private static int land(ServerLevel level, BlockPos column) {
        return level.getChunkSource().getGenerator().getBaseHeight(column.getX(), column.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
    }

    private static BlockPos ground(ServerLevel level, BlockPos column) {
        level.getChunk(column);
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
    }
}
