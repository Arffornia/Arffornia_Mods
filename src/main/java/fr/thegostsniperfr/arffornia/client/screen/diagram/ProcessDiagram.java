package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * A machine whose craft runs through phases, each shown as a step, plus optionally a fire step that feeds the others
 * without being a phase of the craft (the Smelter's fire). The last step is the way out, stuck while the outputs are
 * full; the fire step is stuck while the machine has no fuel, FE or rotation.
 */
abstract class ProcessDiagram implements MachineDiagram {
    private static final String FIRE_KEY = "gui.arffornia.machine.step.fire";
    private static final String HEAT_KEY = "gui.arffornia.machine.step.heat";
    private final float[] phases;
    private final int[] phaseSteps;
    private final int fireStep;
    private final List<String> keys;

    /**
     * @param phases     n + 1 increasing fractions from 0 to 1
     * @param phaseSteps the step of each of the n phases
     * @param fireStep   the step that draws the drive, or -1
     */
    ProcessDiagram(float[] phases, int[] phaseSteps, int fireStep, String... keys) {
        this.phases = phases;
        this.phaseSteps = phaseSteps;
        this.fireStep = fireStep;
        this.keys = List.of(keys);
    }

    float[] phases() {
        return phases;
    }

    @Override
    public List<String> stepKeys() {
        return keys;
    }

    /** A fire step that FE feeds without a firebox is a heater, not a fire (the electric Tunnel Kiln). */
    @Override
    public List<String> stepKeys(DiagramState s) {
        if (fireStep < 0 || !electric(s) || !keys.get(fireStep).equals(FIRE_KEY)) {
            return keys;
        }
        List<String> named = new ArrayList<>(keys);
        named.set(fireStep, HEAT_KEY);
        return List.copyOf(named);
    }

    static boolean electric(DiagramState s) {
        return !s.hasFuel() && s.drive() == MachineData.DRIVE_ENERGY;
    }

    /** The result cannot leave: the outputs are full, or a fluid result has no port to go out through. */
    private static boolean outBlocked(DiagramState s) {
        return s.status() == MachineStatus.OUTPUT_FULL || s.status() == MachineStatus.NO_FLUID_PORT;
    }

    private int outStep() {
        return keys.size() - 1;
    }

    @Override
    public List<StepState> steps(DiagramState s) {
        int current = s.running() ? phaseSteps[s.currentPhase(phases)] : -1;
        List<StepState> states = new ArrayList<>();
        for (int step = 0; step < keys.size(); step++) {
            StepState state;
            if (step == fireStep && s.status() == MachineStatus.NO_ENERGY) {
                state = StepState.BLOCKED;
            } else if (step == outStep() && outBlocked(s)) {
                state = StepState.BLOCKED;
            } else if (!s.running()) {
                state = StepState.IDLE;
            } else if (step == fireStep && !isPhaseStep(step)) {
                state = StepState.DONE;
            } else {
                state = step < current ? StepState.DONE : step == current ? StepState.ACTIVE : StepState.IDLE;
            }
            states.add(state);
        }
        return states;
    }

    private boolean isPhaseStep(int step) {
        for (int s : phaseSteps) {
            if (s == step) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int current(DiagramState s) {
        if (s.status() == MachineStatus.NO_ENERGY) {
            return fireStep;
        }
        if (outBlocked(s)) {
            return outStep();
        }
        return s.running() ? phaseSteps[s.currentPhase(phases)] : -1;
    }

    static Component name(String key) {
        return Component.translatable(key);
    }
}
