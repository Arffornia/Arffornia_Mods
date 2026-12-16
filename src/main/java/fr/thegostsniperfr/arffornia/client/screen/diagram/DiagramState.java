package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineScreenLayout;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.world.level.material.Fluid;

/**
 * What a machine diagram draws from: the synced machine numbers, the screen layout, and the animation clock in ticks.
 *
 * @param progress  the craft's progress, 0..1
 * @param burn      fire left of the fuel item burning, 0..1
 * @param drive     a {@code MachineData.DRIVE_} value
 * @param filledInputs bit i set when input slot i holds something
 */
public record DiagramState(MachineStatus status, float progress, float burn, int drive, boolean hasFuel, boolean hasTank,
                           Fluid fluid, int fluidAmount, int fluidCapacity, int energy, int energyCapacity, int craftTicks,
                           float ticks, MachineScreenLayout layout,
                           int filledInputs) {
    public boolean running() {
        return status == MachineStatus.RUNNING;
    }

    public boolean inputFilled(int slot) {
        return (filledInputs >> slot & 1) != 0;
    }

    public boolean onRotation() {
        return drive == MachineData.DRIVE_ROTATION;
    }

    /**
     * How much flame the firebox shows: the burn left while fuel pays, full while FE or rotation drives a firebox
     * machine. A machine that is not running shows no flame, so a stuck step never looks busy.
     */
    public float fireLit() {
        if (!running()) {
            return 0F;
        }
        return firePowered() ? Math.max(0.25F, burn) : 1F;
    }

    /** Coals still glowing: fuel left in a stopped firebox machine. */
    public boolean embers() {
        return !running() && hasFuel && burn > 0;
    }

    public boolean firePowered() {
        return hasFuel && drive != MachineData.DRIVE_ROTATION && !(drive == MachineData.DRIVE_ENERGY && energy > 0);
    }

    /**
     * The state of a step of a cycle split at {@code bounds} (n + 1 increasing fractions from 0 to 1): steps before the
     * running one are done, the running one is active, the rest wait. Nothing runs while the machine is stopped.
     */
    public StepState phase(int index, float... bounds) {
        if (!running()) {
            return StepState.IDLE;
        }
        int current = currentPhase(bounds);
        return index < current ? StepState.DONE : index == current ? StepState.ACTIVE : StepState.IDLE;
    }

    public int currentPhase(float... bounds) {
        for (int i = 1; i < bounds.length; i++) {
            if (progress < bounds[i]) {
                return i - 1;
            }
        }
        return bounds.length - 2;
    }

    /** How far the current phase has run, 0..1. */
    public float phaseFraction(float... bounds) {
        int i = currentPhase(bounds);
        return (progress - bounds[i]) / Math.max(1e-6F, bounds[i + 1] - bounds[i]);
    }

    /** Seconds left of the craft running, rounded up; 0 when none runs. */
    public int secondsLeft() {
        return running() && craftTicks > 0 ? (int) Math.ceil(craftTicks * (1 - progress) / 20F) : 0;
    }
}
