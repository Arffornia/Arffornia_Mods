package fr.thegostsniperfr.arffornia.rocket;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * A launch seen by players whose client does not have the site: who sees it, which part of the flight, where to look, and
 * the lens that draws it beyond the view distance. The numbers only; no world and no drawing.
 */
public final class FarView {
    /**
     * Horizontal blocks. The ship is about 40 blocks tall: at this distance it still covers some 30 pixels of a 1080p
     * picture at the usual field of view, its trail several hundred. Further away only a dot would climb.
     */
    public static final int RANGE = 1024;
    /** The highest a flight and its trail go before the ship is out of sight, in blocks. */
    public static final double HIGHEST = 1400;
    /** Beyond the furthest corner of {@link #RANGE} by {@link #HIGHEST}. */
    private static final float LENS_FAR = 4096;
    /** Behind all the land the game draws, whose far plane is four view distances away: the corners of the land are at 1.42. */
    private static final double BEHIND_LAND = 0.375;
    private static final float GAME_NEAR = 0.05F;
    /** The last smoke of the trail lives this long after the ship is out of sight. */
    private static final double SHIP_GONE = 10, TRAIL_LEFT = 4;
    /** The second booster lands this long after the first. */
    private static final double SECOND_BOOSTER = 0.45;
    /** A player who turned this close to the launch sees it: half the width of the usual picture. */
    private static final float IN_VIEW = 45, BEHIND = 135;

    /**
     * The land around the site is out of the view distance or lost in its fog, so smoke on the ground would hang in the sky.
     * It thins out towards the horizon: gone under this slope above the eye, whole over that one.
     */
    private static final double SMOKE_GONE = 0.03, SMOKE_WHOLE = 0.16;
    /** Blocks above the site under which no smoke is drawn, for an eye below it or close to it: the cloud of the lift-off. */
    private static final float GROUND_CLOUD = 24;

    public enum Side {
        AHEAD, LEFT, RIGHT, BEHIND
    }

    private FarView() {
    }

    public static boolean isInRange(double dx, double dz) {
        return dx * dx + dz * dz <= (double) RANGE * RANGE;
    }

    /** Whether a client draws and tells a launch itself: it left the site, or never had it, and is still in range. */
    public static boolean isFromAfar(boolean hasSite, double dx, double dz) {
        return !hasSite && isInRange(dx, dz);
    }

    /** From the ignition to the last smoke of the climb, or to the landing of the boosters. The site itself is never drawn, so nothing may stand on it. */
    public static boolean isShown(RocketMotion.Timing timing, double seconds) {
        return seconds >= timing.ignition && seconds < lastSecond(timing);
    }

    public static double lastSecond(RocketMotion.Timing timing) {
        return timing.boosters ? timing.boostersCaught + SECOND_BOOSTER : timing.liftoff + SHIP_GONE + TRAIL_LEFT;
    }

    /** On which side of a player turned to {@code yaw} something {@code dx}, {@code dz} blocks away is. */
    public static Side side(float yaw, double dx, double dz) {
        float turn = Mth.wrapDegrees((float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG) - yaw);
        return Math.abs(turn) <= IN_VIEW ? Side.AHEAD : Math.abs(turn) >= BEHIND ? Side.BEHIND : turn > 0 ? Side.RIGHT : Side.LEFT;
    }

    /** How high above the site the smoke starts to show, for an eye {@code eye} blocks above the site. */
    public static float smokeFrom(double eye, double distance) {
        return (float) Math.max(GROUND_CLOUD, eye + distance * SMOKE_GONE);
    }

    /** How high above the site the smoke is whole. */
    public static float smokeWhole(double eye, double distance) {
        return smokeFrom(eye, distance) + (float) (distance * (SMOKE_WHOLE - SMOKE_GONE));
    }

    /** {@code projection} with the same picture, but near and far planes that hold a flight {@code distance} horizontal blocks away. */
    public static Matrix4f lens(Matrix4f projection, double distance) {
        // Something in a corner of the picture is less far ahead than it is away.
        double corner = 1 / Math.sqrt(1 + 1 / Math.pow(projection.m00(), 2) + 1 / Math.pow(projection.m11(), 2));
        float near = (float) Math.max(8, distance * corner * 0.8), a = (LENS_FAR + near) / (LENS_FAR - near), b = 2 * LENS_FAR * near / (LENS_FAR - near);
        // The game's projection also carries the bobbing of the view, so the depth is rebuilt from its row w, the distance ahead.
        return new Matrix4f(projection).m02(a * projection.m03()).m12(a * projection.m13()).m22(a * projection.m23()).m32(a * projection.m33() - b);
    }

    /** The share of the depth buffer, from here to 1, that is behind the land for a game whose far plane is {@code gameFar} blocks away. */
    public static double depthFrom(float gameFar) {
        return gameFar / (gameFar - GAME_NEAR) * (1 - GAME_NEAR / (BEHIND_LAND * gameFar));
    }
}
