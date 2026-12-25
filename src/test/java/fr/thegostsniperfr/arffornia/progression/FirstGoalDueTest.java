package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FirstGoalDueTest {
    private static final long TEAM = 7;

    @AfterEach
    void forget() {
        SyncedProgressionState.clear();
    }

    private static void know(int openStage, String... done) {
        SyncedProgressionState.set(new ProgressionSnapshot(TEAM, Set.of(), null, false, Set.of(done), openStage));
    }

    @Test
    void theFirstGoalComesBeforeTheTowerOnceTheQuayStands() {
        know(1);

        assertTrue(SyncedProgressionState.isFirstGoalDue(TEAM, ElevatorPhases.FOUNDATION));
    }

    @Test
    void theQuayComesBeforeTheFirstGoal() {
        know(1);

        assertFalse(SyncedProgressionState.isFirstGoalDue(TEAM, ElevatorPhases.KIT));
    }

    @Test
    void theTowerIsAskedForAgainAfterTheFirstDelivery() {
        know(1, "tutorial/first_power");

        assertFalse(SyncedProgressionState.isFirstGoalDue(TEAM, ElevatorPhases.FOUNDATION));
    }

    @Test
    void anotherTeamsSiteStillSaysWhatItWaitsFor() {
        know(1);

        assertFalse(SyncedProgressionState.isFirstGoalDue(TEAM + 1, ElevatorPhases.FOUNDATION));
    }

    @Test
    void nothingIsDueWhileTheTeamsStateIsUnknown() {
        know(ProgressionSnapshot.UNKNOWN_STAGE);

        assertFalse(SyncedProgressionState.isFirstGoalDue(TEAM, ElevatorPhases.FOUNDATION));
    }
}
