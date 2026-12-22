package fr.thegostsniperfr.arffornia.client.launch;

/**
 * Where things are in a launch, as pure functions of its age in seconds. Lengths are blocks, seen from a base
 * {@link #FAR_DISTANCE} away or less.
 */
final class LaunchMotion {
    /** How far a launch outside the loaded chunks seems to be, whatever its real distance: nobody can read it from the sky. */
    static final double FAR_DISTANCE = 320;
    static final double NEAR_DISTANCE = 40;
    static final double RISE_SECONDS = 12;
    static final double TOP = 1500;
    static final double CABLE_DOWN_SECONDS = 2.5;
    static final double CABLE_UP_FROM = 14.5;
    static final double CABLE_SECONDS = 17.5;
    static final double CABIN_START = 3;
    static final double CABIN_GAP_SECONDS = 0.6;
    static final double STAGING_SECONDS = 5.5;
    private static final double LEAN = 210;

    private LaunchMotion() {
    }

    /** Height of the climbing body: a slow start that keeps gaining speed. */
    static double height(double seconds) {
        double p = clamp(seconds / RISE_SECONDS);
        return TOP * Math.pow(p, 2.1);
    }

    /** Sideways lean of the path at that age, so the climb bends like a real one. */
    static double lean(double seconds) {
        double p = clamp(seconds / RISE_SECONDS);
        return LEAN * p * p * p;
    }

    /** Sideways wind in blocks per second: it changes with height, which bends an old trail into a slow wave. */
    static double wind(double height, double seed) {
        return Math.sin(height / 150 + seed) * 1.3 + Math.sin(height / 61 + seed * 2.3) * 0.6;
    }

    /** The lowest point of the cable: let down from the sky, held, then wound up again. */
    static double cableFoot(double seconds) {
        double down = 1 - clamp(seconds / CABLE_DOWN_SECONDS);
        double up = clamp((seconds - CABLE_UP_FROM) / (CABLE_SECONDS - CABLE_UP_FROM));
        return TOP * Math.max(down * down, up * up * up);
    }

    /** Height of the {@code index}-th container on the cable, or -1 before it leaves. */
    static double cabinHeight(double seconds, int index) {
        double age = seconds - CABIN_START - index * CABIN_GAP_SECONDS;
        return age < 0 ? -1 : 13 * age * age + 6 * age;
    }

    static double lifeSeconds(fr.thegostsniperfr.arffornia.launch.LaunchLook look) {
        return switch (look) {
            case CAPSULE -> 32;
            case CABLE -> CABLE_SECONDS;
            case STREAK -> 18;
        };
    }

    static double smooth(double from, double to, double value) {
        double p = clamp((value - from) / (to - from));
        return p * p * (3 - 2 * p);
    }

    static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
