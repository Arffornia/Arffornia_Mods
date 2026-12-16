package fr.thegostsniperfr.arffornia.machine;

/**
 * A rotation input of a machine (spec 028 kinetic input port): it powers a craft while it turns at {@link #MIN_RPM} or
 * more and its network is not overstressed. Implemented by the Create compat block entity, so machine code never touches
 * Create classes.
 */
public interface KineticDrive {
    int MIN_RPM = 32;
    /** Create stress impact of a kinetic port, in stress units per RPM: 128 SU at 32 RPM, half a water wheel. */
    int STRESS_PER_RPM = 4;

    boolean turnsFastEnough();
}
