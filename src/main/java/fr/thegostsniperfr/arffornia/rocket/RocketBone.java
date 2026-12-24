package fr.thegostsniperfr.arffornia.rocket;

import java.util.Locale;

/** Every part of the rocket and its tower that moves on its own; the names are the bones of the Blockbench model. */
public enum RocketBone {
    SHIP, FLAP_L, FLAP_R, DOOR_L, DOOR_R,
    LOAD0, LOAD1, LOAD2, LOAD3, LOAD4, LOAD5, LOAD6, LOAD7, LOAD8, LOAD9, LOAD10, LOAD11,
    CLAMP_L0, CLAMP_L1, CLAMP_R0, CLAMP_R1,
    BOOSTER_L, GRIDFIN_L0, GRIDFIN_L1, GRIDFIN_L2, GRIDFIN_L3,
    BOOSTER_R, GRIDFIN_R0, GRIDFIN_R1, GRIDFIN_R2, GRIDFIN_R3,
    SOOT_SHIP, SOOT_L, SOOT2_L, SOOT_R, SOOT2_R, FROST_SHIP, FROST_L, FROST_R, FROST_TL, FROST_TR,
    HOLD0, HOLD1, HOLD2, HOLD3,
    CARRIAGE, JAW_L, FINGER_L, JAW_R, FINGER_R,
    ARM_L, FORE_L, HEAD_L, CLAW_LA, CLAW_LB, ARM_R, FORE_R, HEAD_R, CLAW_RA, CLAW_RB,
    COUNTERWEIGHT, WINCH, CABLE_L, CABLE_R, SLEW, BOOM, TROLLEY, HANG, ROPE, HOOK, SLING, HOSE_FUEL, HOSE_OX, LEVER,
    PAL0, PAL1, PAL2, PAL3,
    UNIT0_0, UNIT0_1, UNIT0_2, UNIT1_0, UNIT1_1, UNIT1_2, UNIT2_0, UNIT2_1, UNIT2_2, UNIT3_0, UNIT3_1, UNIT3_2,
    CUR0_0, CUR0_1, CUR0_2, CUR1_0, CUR1_1, CUR1_2, CUR2_0, CUR2_1, CUR2_2, CUR3_0, CUR3_1, CUR3_2,
    WHEEL, PINION, PORTK_GEAR;

    public static final RocketBone[] ALL = values();

    public static RocketBone byName(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }

    RocketBone then(int offset) {
        return ALL[ordinal() + offset];
    }
}
