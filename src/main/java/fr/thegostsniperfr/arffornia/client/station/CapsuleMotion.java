package fr.thegostsniperfr.arffornia.client.station;

/**
 * The climb of a milestone capsule, without a game: a constant-acceleration launch for {@link #LAUNCH_SECONDS}, then
 * the speed it reached until the summit, so the whole rise takes {@link #RISE_SECONDS} whatever the tether's height.
 * Positions are fractions of the climb, times are seconds since the launch.
 */
public final class CapsuleMotion {
    public static final double RISE_SECONDS = 12;
    public static final double LAUNCH_SECONDS = 3;
    public static final double FLASH_SECONDS = 1.2;
    public static final double LABEL_SECONDS = 4;
    public static final double LIFE_SECONDS = RISE_SECONDS + FLASH_SECONDS;
    /** The cruise speed in climbs per second: the launch covers half the distance it would at cruise speed. */
    public static final double CRUISE = 1 / (RISE_SECONDS - LAUNCH_SECONDS / 2);
    public static final double FADE_START = 176;
    public static final double FADE_END = 256;
    private static final double LABEL_FADE_IN = 0.3;
    private static final double LABEL_FADE_OUT = 0.6;

    private CapsuleMotion() {
    }

    public static double fraction(double seconds) {
        if (seconds <= 0) {
            return 0;
        }
        if (seconds >= RISE_SECONDS) {
            return 1;
        }
        if (seconds < LAUNCH_SECONDS) {
            return CRUISE * seconds * seconds / (2 * LAUNCH_SECONDS);
        }
        return CRUISE * (LAUNCH_SECONDS / 2 + seconds - LAUNCH_SECONDS);
    }

    /** Climbs per second. */
    public static double speed(double seconds) {
        if (seconds <= 0 || seconds >= RISE_SECONDS) {
            return 0;
        }
        return seconds < LAUNCH_SECONDS ? CRUISE * seconds / LAUNCH_SECONDS : CRUISE;
    }

    /** 0 to 1 through the summit flash, or -1 outside it. */
    public static double flash(double seconds) {
        if (seconds < RISE_SECONDS || seconds >= LIFE_SECONDS) {
            return -1;
        }
        return (seconds - RISE_SECONDS) / FLASH_SECONDS;
    }

    public static double labelAlpha(double seconds) {
        if (seconds < 0 || seconds >= LABEL_SECONDS) {
            return 0;
        }
        return Math.min(1, Math.min(seconds / LABEL_FADE_IN, (LABEL_SECONDS - seconds) / LABEL_FADE_OUT));
    }

    /**
     * 1 up to {@link #FADE_START} blocks from the camera, easing to 0 at {@link #FADE_END}. The capsule passes it the
     * horizontal distance to the tether: a player at the base watching the summit 220 blocks up must still see it.
     */
    public static double distanceFade(double distance) {
        double t = Math.max(0, Math.min(1, (distance - FADE_START) / (FADE_END - FADE_START)));
        return 1 - t * t * (3 - 2 * t);
    }
}
