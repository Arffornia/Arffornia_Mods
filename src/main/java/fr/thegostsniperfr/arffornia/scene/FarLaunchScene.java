package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.rocket.FarView;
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
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * A launch on real terrain seen by a player whose client does not have the site ({@code make scene SCENE=rocket_far
 * SCENE_RENDER_DISTANCE=10}): each distance by day and by night, then the line of text for a player who looks elsewhere.
 */
public final class FarLaunchScene {
    public static final String NAME = "rocket_far";
    private static final BlockPos SPOT = new BlockPos(-368, 0, -148);
    private static final int DAY = 4000, NIGHT = 18000, LEVEL = 2, DIRECTIONS = 32;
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
                    shots.add(shot(elevator, String.format(Locale.ROOT, "far_%04d_%s_%02.0f_full", distance, time == DAY ? "day" : "night", after * 10), eye, target, time, timing.liftoff + after, false));
                }
            }
        }
        Vec3 eye = openView(level, spot, DISTANCES[1]), ahead = new Vec3(spot.getX() - eye.x, 0, spot.getZ() - eye.z);
        shots.add(shot(elevator, "far_hint_left_full", eye, eye.add(-ahead.z, 0, ahead.x), DAY, 2, true));
        shots.add(shot(elevator, "far_hint_behind_full", eye, eye.subtract(ahead), DAY, 2, true));
        return shots;
    }

    private static Shot shot(SpaceElevatorBlockEntity elevator, String name, Vec3 eye, Vec3 target, int time, double seconds, boolean gui) {
        return new Shot(RocketScene.PREFIX + name, eye, target, Optional.empty(), server -> true, server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(time);
            // The packet goes to who is there when the rocket leaves.
            server.getPlayerList().getPlayers().getFirst().teleportTo(level, eye.x, eye.y, eye.z, 0, 0);
            elevator.pad().setShow(RocketShow.held(Size.GOAL, LEVEL, seconds));
            elevator.flightChanged();
        }, gui);
    }

    /** Dry ground {@code distance} blocks from the site with the lowest skyline towards it. */
    private static Vec3 openView(ServerLevel level, BlockPos site, int distance) {
        Vec3 best = null;
        double lowest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < DIRECTIONS; i++) {
            double angle = Math.PI * 2 * i / DIRECTIONS;
            Vec3 way = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            BlockPos at = ground(level, BlockPos.containing(site.getX() - way.x * distance, 0, site.getZ() - way.z * distance));
            if (!level.getFluidState(at.below()).isEmpty()) {
                continue;
            }
            double skyline = 0;
            for (int ahead = 6; ahead < 120; ahead += 6) {
                BlockPos there = BlockPos.containing(at.getX() + way.x * ahead, 0, at.getZ() + way.z * ahead);
                level.getChunk(there);
                skyline = Math.max(skyline, (level.getHeight(Heightmap.Types.MOTION_BLOCKING, there.getX(), there.getZ()) - at.getY() - 1.6) / ahead);
            }
            if (skyline < lowest) {
                lowest = skyline;
                best = Vec3.atBottomCenterOf(at).add(0, 1.62, 0);
            }
        }
        if (best == null) {
            throw new IllegalStateException("no dry ground " + distance + " blocks from the site");
        }
        return best;
    }

    private static BlockPos ground(ServerLevel level, BlockPos column) {
        level.getChunk(column);
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
    }
}
