package fr.thegostsniperfr.arffornia.progression;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StagesTutorialGateTest {
    private static ProgressionSnapshot snapshot(long id, String... done) {
        return new ProgressionSnapshot(id, Set.of(), null, false, Set.of(done), 1);
    }

    @Test
    void aTourRecipeOpensWhenTheSandboxDeliveredItsMilestone() {
        assertTrue(Stages.isUnlocked(snapshot(-1000L, "tutorial/first_power"), "arffornia:tutorial/first_power"));
    }

    @Test
    void aTourRecipeStaysClosedForARealProgressionThatDeliveredTheSameMilestone() {
        assertFalse(Stages.isUnlocked(snapshot(42L, "tutorial/first_power"), "arffornia:tutorial/first_power"));
    }

    @Test
    void aTourRecipeStaysClosedBeforeTheSandboxDelivery() {
        assertFalse(Stages.isUnlocked(snapshot(-1000L), "arffornia:tutorial/first_power"));
    }

    @Test
    void theSandboxListsItsTourGatesForTheCrafterMenu() {
        assertTrue(Stages.unlockedStages(snapshot(-1001L, "tutorial/first_power")).contains("arffornia:tutorial/first_power"));
    }

    @Test
    void aRealProgressionListsNoTourGate() {
        assertFalse(Stages.unlockedStages(snapshot(7L, "tutorial/first_power")).contains("arffornia:tutorial/first_power"));
    }
}
