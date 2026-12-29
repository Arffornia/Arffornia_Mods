package fr.thegostsniperfr.arffornia.client.cosmetic;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How a pet follows its owner, on this client only: it walks behind them, stops near them, steps back when they come onto
 * it, and appears beside them again when it is left behind or stuck. No collision, no entity.
 */
final class PetSteps {
    static final double START = 2.4, STOP = 1.6, TOO_CLOSE = 0.9, LOST = 12;
    private static final double TOP_SPEED = 0.6, GAIN = 0.2, STEP_BACK = 0.12;
    private static final int STUCK_TICKS = 30, GROW_TICKS = 6;
    private static final float TURN = 25;

    /** The floor under a point: the height of the first surface from a step above {@code y} down to a few blocks below, NaN for a wall or a void. */
    @FunctionalInterface
    interface Ground {
        double at(double x, double y, double z);
    }

    private Vec3 at = Vec3.ZERO, before = Vec3.ZERO;
    private float yaw, yawBefore;
    private int age, stuck;
    private boolean isOut, isFollowing;

    /** The owner flies, swims, rides or left: the pet is put away, and comes back beside them. */
    void putAway() {
        isOut = false;
    }

    void tick(Vec3 owner, float ownerYaw, Ground ground) {
        if (!isOut || at.distanceToSqr(owner) > LOST * LOST || stuck > STUCK_TICKS) {
            appear(owner, ownerYaw, ground);
            return;
        }
        before = at;
        yawBefore = yaw;
        age++;
        double dx = owner.x - at.x, dz = owner.z - at.z, distance = Math.sqrt(dx * dx + dz * dz);
        isFollowing = distance > (isFollowing ? STOP : START);
        if (isFollowing) {
            double speed = Math.min(TOP_SPEED, (distance - STOP + 0.3) * GAIN);
            boolean hasMoved = step(dx / distance * speed, dz / distance * speed, ground);
            stuck = hasMoved ? 0 : stuck + 1;
        } else {
            stuck = 0;
            if (distance < TOO_CLOSE && distance > 1e-3) {
                step(-dx / distance * STEP_BACK, -dz / distance * STEP_BACK, ground);
            }
        }
        if (distance > 1e-3) {
            float wanted = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
            yaw += Mth.clamp(Mth.wrapDegrees(wanted - yaw), -TURN, TURN);
        }
    }

    /** Along a wall when the straight way is closed. */
    private boolean step(double dx, double dz, Ground ground) {
        return moveTo(at.x + dx, at.z + dz, ground) || Math.abs(dx) > 0.02 && moveTo(at.x + dx, at.z, ground) || Math.abs(dz) > 0.02 && moveTo(at.x, at.z + dz, ground);
    }

    private boolean moveTo(double x, double z, Ground ground) {
        double floor = ground.at(x, at.y, z);
        if (Double.isNaN(floor)) {
            return false;
        }
        at = new Vec3(x, floor > at.y ? Math.min(floor, at.y + 0.35) : Math.max(floor, at.y - 0.5), z);
        return true;
    }

    /** Behind the owner, else on a side, else at their feet; not at all over a void. */
    private void appear(Vec3 owner, float ownerYaw, Ground ground) {
        isOut = false;
        for (float side : new float[] {150, -150, 90, -90, 180}) {
            Vec3 place = owner.add(Vec3.directionFromRotation(0, ownerYaw + side).scale(STOP));
            if (stand(place, owner.y, ownerYaw, ground)) {
                return;
            }
        }
        stand(owner, owner.y, ownerYaw, ground);
    }

    private boolean stand(Vec3 place, double y, float towards, Ground ground) {
        double floor = ground.at(place.x, y, place.z);
        if (Double.isNaN(floor)) {
            return false;
        }
        before = at = new Vec3(place.x, floor, place.z);
        yawBefore = yaw = towards;
        age = 0;
        stuck = 0;
        isOut = true;
        isFollowing = false;
        return true;
    }

    boolean isOut() {
        return isOut;
    }

    Vec3 position(float partialTick) {
        return before.lerp(at, partialTick);
    }

    float yaw(float partialTick) {
        return Mth.rotLerp(partialTick, yawBefore, yaw);
    }

    /** It grows in a few ticks when it appears, rather than popping up. */
    float size(float partialTick) {
        return Math.min(1, (age + partialTick) / GROW_TICKS);
    }

    /** In blocks per second. */
    double speed() {
        return at.subtract(before).horizontalDistance() * 20;
    }
}
