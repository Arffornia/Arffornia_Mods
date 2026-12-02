package fr.thegostsniperfr.arffornia.machine.stats;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * A number a machine's balance depends on (spec 002 {@code machine_stats}, spec 022 caps rule). The code sets its
 * default and its hard maximum; the data map may lower it, never raise it above {@link #max()}.
 */
public enum MachineStat implements StringRepresentable {
    /** Mirrors one Heliostat receiver accepts. */
    MAX_MIRRORS(48, 48),
    /** Heat one mirror sends at noon in clear weather. */
    MIRROR_HEAT(10, 50),
    /** The receiver's heat never reaches this; see {@code HeliostatMath.cappedHeat}. */
    HEAT_CAP(300, 1_000),
    RAIN_FACTOR(0.4, 1),
    THUNDER_FACTOR(0.1, 1),
    /** mB of steam per second for each point of heat. */
    STEAM_PER_HEAT(1, 4),
    TURBINE_FE_PER_STEAM(10, 20),
    /** mB of steam a turbine burns per tick at most, which caps its FE per tick. */
    TURBINE_STEAM_PER_TICK(20, 100);

    public static final Codec<MachineStat> CODEC = StringRepresentable.fromEnum(MachineStat::values);

    private final double defaultValue;
    private final double max;

    MachineStat(double defaultValue, double max) {
        this.defaultValue = defaultValue;
        this.max = max;
    }

    public double defaultValue() {
        return defaultValue;
    }

    public double max() {
        return max;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
