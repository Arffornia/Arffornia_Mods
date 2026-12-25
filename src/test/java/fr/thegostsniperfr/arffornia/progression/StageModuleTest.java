package fr.thegostsniperfr.arffornia.progression;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private static final ProgressionModel MODEL = new ProgressionModel(1, "etag", Map.of("mekanism/ore",
            new ProgressionModel.Rule(3, List.of(), Map.of(), "", Map.of(), List.of("mekanism:purification_chamber"))));

    private static Optional<String> goalBefore(String part, int delivered, String... done) {
        return new StageModule(3, 0, 12, 0.4, List.of(new StageModule.Part(part, 32, delivered)))
                .goalBefore(MODEL, new ProgressionSnapshot(1, Set.of(), null, false, Set.of(done), 3));
    }

    @Test
    void theMatrixCoreWaitsForTheGoalOfThePurificationChamber() {
        assertEquals(Optional.of("mekanism/ore"), goalBefore("arffornia:matrix_core", 0));
    }

    @Test
    void noGoalStandsBeforeAModuleOnceDoneOnceDeliveredOrForAnotherPart() {
        assertEquals(Optional.empty(), goalBefore("arffornia:matrix_core", 0, "mekanism/ore"));
        assertEquals(Optional.empty(), goalBefore("arffornia:matrix_core", 32));
        assertEquals(Optional.empty(), goalBefore("arffornia:seed_core", 0));
    }
}
