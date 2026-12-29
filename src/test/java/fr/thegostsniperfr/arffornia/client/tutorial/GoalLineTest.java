package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket.Kind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoalLineTest {
    @Test
    void pickingAGoalIsNotAskedDuringAStepThatWaitsForSomethingElse() {
        assertTrue(GoalLine.hidden(Kind.CHOOSE, true, "item_crafted"));
    }

    @Test
    void pickingAGoalIsAskedDuringTheStepThatWaitsForIt() {
        assertFalse(GoalLine.hidden(Kind.CHOOSE, true, "milestone_targeted"));
    }

    @Test
    void theChosenGoalStaysOnScreenDuringAnyStep() {
        assertFalse(GoalLine.hidden(Kind.MILESTONE, true, "item_crafted"));
    }

    @Test
    void pickingAGoalIsAskedWhenNoTutorialShows() {
        assertFalse(GoalLine.hidden(Kind.CHOOSE, false, ""));
    }

    @Test
    void finishingTheTourIsNotAskedDuringItsOwnSteps() {
        assertTrue(GoalLine.hidden(Kind.TOUR, true, "item_crafted"));
    }

    @Test
    void finishingTheTourIsAskedOutsideOfIt() {
        assertFalse(GoalLine.hidden(Kind.TOUR, false, ""));
    }

    @Test
    void theLessonToTakeIsNotAskedDuringAStep() {
        assertTrue(GoalLine.hidden(Kind.LESSON, true, "item_crafted"));
    }
}
