package fr.thegostsniperfr.arffornia.machine;

import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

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
    /** The {@link RedstoneMode} of the machine, by ordinal. */
    public static final int REDSTONE = 10;
    /** Registry id of the fluid {@link MachineStatus#NO_FLUID} waits for, else 0, the empty fluid. */
    public static final int MISSING_FLUID = 11;
    /** The recipe a player locked: 0 for none, else 1 plus its place in {@link MachineRecipe#allOf}; {@link #UNKNOWN_RECIPE} when it is gone. */
    public static final int RECIPE = 12;
    public static final int COUNT = 13;
    public static final int UNKNOWN_RECIPE = -1;
    public static final int PROGRESS_SCALE = 1000;

    private MachineData() {
    }

    public static int scaledProgress(int progress, int maxProgress) {
        return maxProgress > 0 ? (int) Math.min(PROGRESS_SCALE, (long) progress * PROGRESS_SCALE / maxProgress) : 0;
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

    public static RedstoneMode redstone(ContainerData data) {
        return RedstoneMode.byOrdinal(data.get(REDSTONE));
    }

    public static MachineStatus status(ContainerData data) {
        return MachineStatus.byOrdinal(data.get(STATUS));
    }

    /** The status as the screen says it: a missing fluid by its name, so the player knows what to fetch. */
    public static Component statusText(ContainerData data) {
        MachineStatus status = status(data);
        Fluid missing = BuiltInRegistries.FLUID.byId(data.get(MISSING_FLUID));
        return status == MachineStatus.NO_FLUID && missing != Fluids.EMPTY
                ? Component.translatable(status.translationKey() + ".named", new FluidStack(missing, 1).getHoverName())
                : Component.translatable(status.translationKey());
    }
}
