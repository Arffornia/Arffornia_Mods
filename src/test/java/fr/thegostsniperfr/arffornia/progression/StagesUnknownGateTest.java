package fr.thegostsniperfr.arffornia.progression;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;

class StagesUnknownGateTest {
    /** A typo in a datapack must lock a recipe, not give it to everybody. */
    @ParameterizedTest
    @ValueSource(strings = {"", "create/press", "arffornia:milestones/create/press", "arffornia:stages/1", "minecraft:stage/1",
            "arffornia:stage/x", "arffornia:stage/0", "arffornia:milestone/", "arffornia:milestone/Create/Press"})
    void aGateWithAnUnknownNameStaysClosed(String gate) {
        ProgressionSnapshot everythingDone = new ProgressionSnapshot(42, Set.of(1), null, false, Set.of("create/press"), 9);

        assertFalse(Stages.isUnlocked(everythingDone, gate), gate);
    }
}
