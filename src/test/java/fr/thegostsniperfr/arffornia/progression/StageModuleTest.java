package fr.thegostsniperfr.arffornia.progression;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StageModuleTest {
    private static StageModule module(int done, int delivered) {
        return new StageModule(1, done, 6, 1, List.of(new StageModule.Part("arffornia:seed_core", 16, delivered)));
    }

    @Test
    void isTheLastStepOnceTheStageHasItsMilestones() {
        assertTrue(module(6, 4).isLastStep());
    }

    @Test
    void isNotTheLastStepWhileMilestonesAreMissingOrOnceDelivered() {
        assertFalse(module(5, 4).isLastStep());
        assertFalse(module(6, 16).isLastStep());
    }
}
