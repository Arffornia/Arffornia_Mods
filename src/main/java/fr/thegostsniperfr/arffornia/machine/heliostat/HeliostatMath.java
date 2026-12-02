package fr.thegostsniperfr.arffornia.machine.heliostat;

import net.minecraft.util.Mth;

/** The Heliostat Field's heat formulas (spec 022), free of any world access. */
public final class HeliostatMath {
    private HeliostatMath() {
    }

    /** 1 at noon, 0 from sunset to sunrise; {@code sunAngle} is {@code Level.getSunAngle}, 0 at noon. */
    public static double sunFactor(float sunAngle) {
        return Math.max(0, Math.cos(sunAngle));
    }

    /**
     * 1 in clear weather, {@code rainFactor} in full rain, {@code thunderFactor} in a full storm, in between while the
     * weather changes. {@code thunder} is {@code Level.getThunderLevel}, which is already 0 without rain.
     */
    public static double weatherFactor(float rain, float thunder, double rainFactor, double thunderFactor) {
        double wet = Mth.lerp(Mth.clamp(rain, 0, 1), 1.0, rainFactor);
        return Mth.lerp(Mth.clamp(thunder, 0, 1), wet, thunderFactor);
    }

    /**
     * Mirror heat after the receiver's hard cap: close to {@code raw} for a few mirrors, about 63 % of the cap when
     * {@code raw} equals it, and never above it, so the last mirror added is never the best one.
     */
    public static double cappedHeat(double raw, double cap) {
        if (cap <= 0 || raw <= 0) {
            return 0;
        }
        return cap * (1 - Math.exp(-raw / cap));
    }
}
