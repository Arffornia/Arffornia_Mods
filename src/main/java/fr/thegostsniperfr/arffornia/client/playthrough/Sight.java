package fr.thegostsniperfr.arffornia.client.playthrough;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Where to point the crosshair to hit a block. The player's spot is chosen and the view is turned with this one answer:
 * two separate estimates disagree on a face seen almost edge-on.
 */
final class Sight {
    /** How far from the wanted angle, in degrees, a turn of the view may stop. */
    static final float TURN_TOLERANCE = 0.6f;
    /** A little under the game's own 4.5 blocks. */
    private static final double REACH = 4.4;
    static final double EYE_HEIGHT = 1.62;
    static final double SNEAKING_EYE_HEIGHT = 1.27;
    private static final double FACE = 0.49;
    private static final double[][] ON_FACE = {{0, 0}, {0.3, 0}, {-0.3, 0}, {0, 0.3}, {0, -0.3}};

    /** The first block between two points, or a miss. */
    @FunctionalInterface
    interface Ray {
        BlockHitResult cast(Vec3 from, Vec3 to);
    }

    private Sight() {
    }

    /** A point that puts the crosshair on {@code pos} (on its face {@code only} when given) wherever the turn stops within the tolerance. */
    @Nullable
    static Vec3 aimPoint(Ray ray, Vec3 eye, BlockPos pos, @Nullable Direction only) {
        Vec3 centre = Vec3.atCenterOf(pos);
        List<Direction> faces = only != null ? List.of(only) : Arrays.stream(Direction.values())
                .sorted(Comparator.comparingDouble(face -> centre.relative(face, FACE).distanceToSqr(eye))).toList();
        for (Direction face : faces) {
            Direction.Axis across = face.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
            Direction.Axis along = face.getAxis() == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
            for (double[] offset : ON_FACE) {
                Vec3 point = centre.relative(face, FACE).with(across, centre.get(across) + offset[0]).with(along, centre.get(along) + offset[1]);
                if (isSteady(ray, eye, point, pos, only)) {
                    return point;
                }
            }
        }
        return null;
    }

    /** True when a player whose feet are at {@code feet} can click a face beside {@code pos}, the one on the side {@code only} when given: they sneak for that one. */
    static boolean canPlaceFrom(Ray ray, Predicate<BlockPos> solid, Vec3 feet, BlockPos pos, @Nullable Direction only) {
        Vec3 eye = feet.add(0, only == null ? EYE_HEIGHT : SNEAKING_EYE_HEIGHT, 0);
        for (Direction side : only == null ? Direction.values() : new Direction[] {only}) {
            BlockPos against = pos.relative(side);
            if (solid.test(against) && aimPoint(ray, eye, against, side.getOpposite()) != null) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSteady(Ray ray, Vec3 eye, Vec3 point, BlockPos pos, @Nullable Direction only) {
        Vec3 view = point.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-view.x, view.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(view.y, view.horizontalDistance()));
        for (int yawSide = -1; yawSide <= 1; yawSide++) {
            for (int pitchSide = -1; pitchSide <= 1; pitchSide++) {
                Vec3 turned = Vec3.directionFromRotation(pitch + pitchSide * TURN_TOLERANCE, yaw + yawSide * TURN_TOLERANCE);
                BlockHitResult hit = ray.cast(eye, eye.add(turned.scale(REACH)));
                if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos) || only != null && hit.getDirection() != only) {
                    return false;
                }
            }
        }
        return true;
    }
}
