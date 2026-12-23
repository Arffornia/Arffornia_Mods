package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.machine.MachineStatus;

/**
 * What the Smelter screen shows, read from the menu's synced numbers only: the sentence at the top, the part that stops
 * the machine, whether the fire burns, how full the bath is and whether it has set.
 *
 * @param progress   craft progress in thousandths, also the bath level: the charge melts into it as the recipe runs
 * @param burn       fire left in the firebox, in thousandths of the fuel item burning
 * @param hasFirebox false when a kinetic port drives the Smelter in place of its firebox hatch: no fire, no coal
 * @param fuelLoaded fuel waits in the firebox's slot
 * @param tarInTank  the tar tank (only with a fluid port) holds tar, which can stop a batch as output full
 */
public record SmelterState(MachineStatus status, int progress, int burn, Charge charge, boolean hasFirebox, boolean fuelLoaded,
                           boolean tarInTank) {
    /** What is in the charge slots, judged by the recipes: nothing, part of a recipe, all of one, or something none takes. */
    public enum Charge { EMPTY, PARTIAL, COMPLETE, REFUSED }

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

    /** The lang key of the sentence at the top of the screen; {@code %s} is the charge's name while it runs, else what the recipe
     * still needs. */
    public String sentenceKey() {
        return switch (status) {
            case RUNNING -> "gui.arffornia.smelter.state.melting";
            case NO_ENERGY -> hasFirebox ? "gui.arffornia.smelter.state.no_fuel" : "gui.arffornia.smelter.state.no_rotation";
            // the machine reports one OUTPUT_FULL for items and tar alike: with tar in the tank, name both fixes
            case OUTPUT_FULL -> tarInTank ? "gui.arffornia.smelter.state.output_or_tank" : "gui.arffornia.smelter.state.output_full";
            case IDLE -> switch (charge) {
                case EMPTY -> hasFirebox && !burning() && !fuelLoaded ? "gui.arffornia.smelter.state.waiting_fuel" : "gui.arffornia.smelter.state.waiting";
                case PARTIAL -> "gui.arffornia.smelter.state.partial";
                case COMPLETE -> "gui.arffornia.smelter.state.ready";
                case REFUSED -> "gui.arffornia.smelter.state.refused";
            };
            default -> status.translationKey();
        };
    }

    /** The few words of the header's state chip; the full sentence is {@link #sentenceKey()}. */
    public String chipKey() {
        return switch (status) {
            case RUNNING -> "gui.arffornia.smelter.chip.running";
            case REDSTONE -> "gui.arffornia.smelter.chip.redstone";
            // one word for every stop, as on the current-smelt card; the red card and the sentence name the cause
            default -> mood() == Mood.BLOCKED ? "gui.arffornia.smelter.chip.stopped" : "gui.arffornia.smelter.chip.waiting";
        };
    }

    /** The current-smelt card's heading: the same state word as the chip. */
    public String smeltKey() {
        if (running()) {
            return "gui.arffornia.smelter.smelt.running";
        }
        if (status == MachineStatus.REDSTONE) {
            return "gui.arffornia.smelter.smelt.paused";
        }
        return mood() == Mood.BLOCKED ? "gui.arffornia.smelter.smelt.stopped" : "gui.arffornia.smelter.smelt.idle";
    }
}
