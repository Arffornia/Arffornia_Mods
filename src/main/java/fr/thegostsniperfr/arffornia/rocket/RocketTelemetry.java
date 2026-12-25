package fr.thegostsniperfr.arffornia.rocket;

/**
 * What the rocket's instruments read. The rocket drawn stops a few hundred blocks up, out of sight, so this is the journey
 * it stands for: up and back in the time the motion gives it, from the lift-off until the tower catches it.
 */
public record RocketTelemetry(double kilometres, double kilometresPerHour) {
    /** Higher for a longer flight, so that every flight goes about as fast. */
    private static final double APOGEE_PER_SECOND = 1.25;
    /** Kilometres a second along the ground at the top, where the climb itself stands still. */
    private static final double CRUISE = 5;

    public static boolean isFlying(RocketMotion.Timing timing, double seconds) {
        return seconds >= timing.liftoff && seconds < timing.shipCaught;
    }

    public static RocketTelemetry at(RocketMotion.Timing timing, double seconds) {
        double lasts = timing.shipCaught - timing.liftoff, apogee = APOGEE_PER_SECOND * lasts;
        double turn = Math.PI * Math.clamp((seconds - timing.liftoff) / lasts, 0, 1), sin = Math.sin(turn);
        // The cube keeps the first and the last seconds slow, as seen from the ground.
        double climb = 3 * apogee * Math.PI / lasts * sin * sin * Math.cos(turn), along = CRUISE * Math.pow(sin, 4);
        return new RocketTelemetry(apogee * sin * sin * sin, 3600 * Math.hypot(climb, along));
    }
}
