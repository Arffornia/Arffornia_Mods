package fr.thegostsniperfr.arffornia.block.spaceelevator;

/**
 * The console's launch lever. At rest it leans {@link #REST_DEGREES} towards the player; a launch throws it back
 * towards the tower, holds it there while the capsule leaves, then lets it fall back. Both moves ease in and out.
 * Client only, on the render clock: game time is rewound by the server's time packets when the server lags.
 */
public final class ConsoleLever {
    /** Lean towards the console's front; positive leans towards the player. */
    public static final float REST_DEGREES = 22.5F;
    /** As far back as the knob stays inside the controller's block cell. */
    public static final float LAUNCH_DEGREES = -25F;
    public static final int THROW_TICKS = 10;
    public static final int HOLD_TICKS = 10;
    public static final int RETURN_TICKS = 12;
    public static final int DURATION_TICKS = THROW_TICKS + HOLD_TICKS + RETURN_TICKS;

    /** NaN until a launch is seen, which {@link #lean} takes as at rest. */
    private double thrownTick = Double.NaN;

    public void throwAt(double renderTick) {
        thrownTick = renderTick;
    }

    public float leanAt(double renderTick) {
        return lean(renderTick - thrownTick);
    }

    /** The lean {@code ticks} after a launch (fractional for frames between ticks); at rest before and after it. */
    static float lean(double ticks) {
        if (!(ticks >= 0) || ticks >= DURATION_TICKS) {
            return REST_DEGREES;
        }
        if (ticks < THROW_TICKS) {
            return between(REST_DEGREES, LAUNCH_DEGREES, ticks / THROW_TICKS);
        }
        if (ticks < THROW_TICKS + HOLD_TICKS) {
            return LAUNCH_DEGREES;
        }
        return between(LAUNCH_DEGREES, REST_DEGREES, (ticks - THROW_TICKS - HOLD_TICKS) / RETURN_TICKS);
    }

    private static float between(float from, float to, double progress) {
        double eased = progress * progress * progress * (progress * (progress * 6 - 15) + 10);
        return (float) (from + (to - from) * eased);
    }
}
