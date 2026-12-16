package fr.thegostsniperfr.arffornia.client.screen.diagram;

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
            } else if (step == outStep() && s.status() == MachineStatus.OUTPUT_FULL) {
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
        if (s.status() == MachineStatus.OUTPUT_FULL) {
            return outStep();
        }
        return s.running() ? phaseSteps[s.currentPhase(phases)] : -1;
    }

    static Component name(String key) {
        return Component.translatable(key);
    }
}
