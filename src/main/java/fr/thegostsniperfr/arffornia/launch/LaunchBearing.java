package fr.thegostsniperfr.arffornia.launch;

import net.minecraft.util.Mth;

/**
 * The compass direction of a launch, rounded to {@link #STEP_DEGREES}: enough to look the right way, too coarse for a
 * modified client to work out where the base is from one launch.
 */
public final class LaunchBearing {
    public static final int STEP_DEGREES = 10;
    public static final int STEPS = 360 / STEP_DEGREES;

    private LaunchBearing() {
    }

    /** Steps clockwise from north, from 0 to {@link #STEPS} - 1. */
    public static int step(double fromX, double fromZ, double toX, double toZ) {
        double degrees = Math.toDegrees(Mth.atan2(toX - fromX, fromZ - toZ));
        return Math.floorMod((int) Math.round(degrees / STEP_DEGREES), STEPS);
    }

    public static double radians(int step) {
        return Math.toRadians(step * (double) STEP_DEGREES);
    }
}
