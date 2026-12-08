package fr.thegostsniperfr.arffornia.progression;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StagesRequirementTest {
    @Test
    void aMilestoneGateNamesItsKey() {
        assertEquals(Optional.of(new Stages.Requirement.Milestone("create/sand_paper")), Stages.requirement("arffornia:milestone/create/sand_paper"));
    }

    @Test
    void aStageGateNamesItsNumber() {
        assertEquals(Optional.of(new Stages.Requirement.Stage(3)), Stages.requirement("arffornia:stage/3"));
    }

    @Test
    void aTourGateNamesItsTutorialMilestone() {
        assertEquals(Optional.of(new Stages.Requirement.Milestone("tutorial/first_power")), Stages.requirement("arffornia:tutorial/first_power"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"arffornia:stage/0", "arffornia:stage/x", "arffornia:milestone/Bad Key", "minecraft:stage/1", "arffornia:tutorial/"})
    void anythingElseIsNoGate(String gate) {
        assertTrue(Stages.requirement(gate).isEmpty(), gate);
    }
}
