package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.machine.MachineStatus;

/**
 * What the Smelter screen shows, read from the menu's synced numbers only: the sentence at the top, the part that stops
 * the machine, whether the fire burns, how full the bath is and whether it has set.
 *
 * @param progress   craft progress in thousandths, also the bath level: the charge melts into it as the recipe runs
 * @param burn       fire left in the firebox, in thousandths of the fuel item burning
 * @param hasFirebox false when a kinetic port drives the Smelter in place of its firebox hatch: no fire, no coal
 * @param tarInTank  the tar tank (only with a fluid port) holds tar, which can stop a batch as output full
 */
public record SmelterState(MachineStatus status, int progress, int burn, boolean chargeEmpty, boolean hasFirebox, boolean tarInTank) {
    /** The part the player looks at to fix a stop. */
    public enum Part { NONE, CHARGE, FIREBOX, OUTPUT }

    public enum Mood { RUNNING, WAITING, BLOCKED }

    /** Coal burns in the firebox. A kinetic-driven Smelter never shows a fire. */
    public boolean burning() {
        return hasFirebox && burn > 0;
    }

    public boolean running() {
        return status == MachineStatus.RUNNING;
    }

    public float bathLevel() {
        return Math.max(0, Math.min(1, progress / 1000F));
    }

    /** Metal left in the dish with the fire out sets into a crust; a kinetic Smelter keeps it molten while it turns. */
    public boolean frozen() {
        return bathLevel() > 0.02F && hasFirebox && !burning() && !running();
    }

    /**
     * Only stops a player fixes at one part get a marker there; a machine that is not formed or locked is stopped as a
     * whole, and its sentence says so.
     */
    public Part fault() {
        return switch (status) {
            case NO_ENERGY -> hasFirebox ? Part.FIREBOX : Part.NONE;
            case OUTPUT_FULL -> Part.OUTPUT;
            default -> Part.NONE;
        };
    }

    public Mood mood() {
        if (running()) {
            return Mood.RUNNING;
        }
        return switch (status) {
            case NO_ENERGY, OUTPUT_FULL, LOCKED, NOT_FORMED, TOO_SMALL, NO_FLUID_PORT -> Mood.BLOCKED;
            default -> Mood.WAITING;
        };
    }

    /** The lang key of the sentence at the top of the screen; {@code %s} in the running sentence is the charge's name. */
    public String sentenceKey() {
        return switch (status) {
            case RUNNING -> "gui.arffornia.smelter.state.melting";
            case NO_ENERGY -> hasFirebox ? "gui.arffornia.smelter.state.no_fuel" : "gui.arffornia.smelter.state.no_rotation";
            // the machine reports one OUTPUT_FULL for items and tar alike: with tar in the tank, name both fixes
            case OUTPUT_FULL -> tarInTank ? "gui.arffornia.smelter.state.output_or_tank" : "gui.arffornia.smelter.state.output_full";
            // idle with a charge: no recipe takes it yet, either too little of it or nothing that melts here
            case IDLE -> chargeEmpty ? hasFirebox ? "gui.arffornia.smelter.state.waiting" : "gui.arffornia.smelter.state.waiting_kinetic"
                    : "gui.arffornia.smelter.state.nothing";
            default -> status.translationKey();
        };
    }

    /** The few words of the header's state chip; the full sentence is {@link #sentenceKey()}. */
    public String chipKey() {
        return switch (status) {
            case RUNNING -> "gui.arffornia.smelter.chip.running";
            case NO_ENERGY -> hasFirebox ? "gui.arffornia.smelter.chip.no_fuel" : "gui.arffornia.smelter.chip.no_rotation";
            case OUTPUT_FULL -> "gui.arffornia.smelter.chip.output_full";
            case REDSTONE -> "gui.arffornia.smelter.chip.redstone";
            default -> mood() == Mood.BLOCKED ? "gui.arffornia.smelter.chip.stopped" : "gui.arffornia.smelter.chip.waiting";
        };
    }

    /** The current-smelt card's heading: a batch under way, one held part-melted, or none. */
    public String smeltKey() {
        if (running()) {
            return "gui.arffornia.smelter.smelt.running";
        }
        return progress > 0 ? "gui.arffornia.smelter.smelt.paused" : "gui.arffornia.smelter.smelt.idle";
    }

    /** The word under the firebox. */
    public String fireKey() {
        return burning() ? "gui.arffornia.smelter.fire.lit" : "gui.arffornia.smelter.fire.out";
    }
}
