package fr.thegostsniperfr.arffornia.machine;

import net.minecraft.world.inventory.ContainerData;

/**
 * The numbers a machine screen shows. Menus sync data slots as 16-bit shorts, so energy values travel as two halves.
 */
public final class MachineData {
    /** Craft progress in thousandths, so recipes longer than a short's range still draw a correct arrow. */
    public static final int PROGRESS = 0;
    public static final int ENERGY_LOW = 1;
    public static final int ENERGY_HIGH = 2;
    public static final int CAPACITY_LOW = 3;
    public static final int CAPACITY_HIGH = 4;
    public static final int STATUS = 5;
    /** Fire left in a firebox machine, in {@link #PROGRESS_SCALE} parts of the fuel item burning. */
    public static final int BURN = 6;
    /** The tank the screen shows (the Assembler's fluid input, the Smelter's tar): amount and capacity in mB, fluid id. */
    public static final int FLUID_AMOUNT = 7;
    public static final int FLUID_CAPACITY = 8;
    public static final int FLUID_ID = 9;
    /** Ticks of one craft of the recipe running or last run, capped to a short: the screen's time left. */
    public static final int TIME = 10;
    /** What powers the machine, one of the {@code DRIVE_} values: the screen draws a fire, a shaft or a cable. */
    public static final int DRIVE = 11;
    public static final int COUNT = 12;
    public static final int DRIVE_ENERGY = 0;
    public static final int DRIVE_FUEL = 1;
    public static final int DRIVE_ROTATION = 2;
    public static final int PROGRESS_SCALE = 1000;

    private MachineData() {
    }

    public static int scaledProgress(int progress, int maxProgress) {
        return maxProgress > 0 ? (int) Math.min(PROGRESS_SCALE, (long) progress * PROGRESS_SCALE / maxProgress) : 0;
    }

    public static int time(int ticks) {
        return Math.clamp(ticks, 0, Short.MAX_VALUE);
    }

    public static int low(int value) {
        return value & 0xFFFF;
    }

    public static int high(int value) {
        return (value >>> 16) & 0xFFFF;
    }

    public static int join(int low, int high) {
        return (high & 0xFFFF) << 16 | (low & 0xFFFF);
    }

    public static int energy(ContainerData data) {
        return join(data.get(ENERGY_LOW), data.get(ENERGY_HIGH));
    }

    public static int capacity(ContainerData data) {
        return join(data.get(CAPACITY_LOW), data.get(CAPACITY_HIGH));
    }

    public static MachineStatus status(ContainerData data) {
        return MachineStatus.byOrdinal(data.get(STATUS));
    }
}
