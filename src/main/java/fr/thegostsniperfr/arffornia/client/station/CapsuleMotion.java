package fr.thegostsniperfr.arffornia.client.station;

/**
 * The climb of a milestone capsule, without a game: a constant-acceleration launch for {@link #LAUNCH_SECONDS}, then
 * the speed it reached until the summit, so the whole rise takes {@link #RISE_SECONDS} whatever the tether's height.
 * Positions are fractions of the climb, times are seconds since the launch.
 */
public final class CapsuleMotion {
    public static final double RISE_SECONDS = 12;
    public static final double LAUNCH_SECONDS = 3;
    public static final double FLASH_SECONDS = 1.5;
    public static final double LABEL_SECONDS = 4;
    /** How long the tether glows where the capsule passed. */
    public static final double TRAIL_SECONDS = 3;
    /** Half the height of the bright band travelling with the capsule, in blocks. */
    public static final double WAVE_HALF = 3;
    private static final double TRAIL_PEAK = 0.6;
    public static final double LIFE_SECONDS = RISE_SECONDS + Math.max(FLASH_SECONDS, TRAIL_SECONDS);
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

    /** When the capsule reaches {@code fraction} of the climb: the inverse of {@link #fraction}. */
    public static double secondsAt(double fraction) {
        if (fraction <= 0) {
            return 0;
        }
        if (fraction >= 1) {
            return RISE_SECONDS;
        }
        double launched = CRUISE * LAUNCH_SECONDS / 2;
        if (fraction < launched) {
            return Math.sqrt(2 * LAUNCH_SECONDS * fraction / CRUISE);
        }
        return fraction / CRUISE + LAUNCH_SECONDS / 2;
    }

    /**
     * How bright the tether is {@code height} blocks above the capsule's starting centre: a {@link #WAVE_HALF}-wide band
     * peaking at the capsule's centre, which fades after it docks, and under it a trail fading over
     * {@link #TRAIL_SECONDS} since the capsule passed. {@code climb} is the climb's height in blocks.
     */
    public static double wave(double height, double climb, double seconds) {
        if (seconds < 0 || seconds >= LIFE_SECONDS) {
            return 0;
        }
        double centre = fraction(seconds) * climb;
        double off = (height - centre) / WAVE_HALF;
        double docked = seconds <= RISE_SECONDS ? 1 : Math.max(0, 1 - (seconds - RISE_SECONDS) / FLASH_SECONDS);
        double band = Math.abs(off) < 1 ? (1 - off * off) * docked : 0;
        double trail = 0;
        if (height >= 0 && height <= centre) {
            double age = (seconds - secondsAt(height / climb)) / TRAIL_SECONDS;
            trail = age < 1 ? TRAIL_PEAK * (1 - age) * (1 - age) : 0;
        }
        return Math.max(band, trail);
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
        if (seconds < RISE_SECONDS || seconds >= RISE_SECONDS + FLASH_SECONDS) {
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
