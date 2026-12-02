package fr.thegostsniperfr.arffornia.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TipsTest {
    @Test
    void aHighPriorityTipShowsAtOnce() {
        assertTrue(TipPacing.mayShow(TutorialStep.Priority.HIGH, 1_000, 1_001));
    }

    @Test
    void aNormalTipWaitsTwoMinutesAfterThePreviousOne() {
        assertFalse(TipPacing.mayShow(TutorialStep.Priority.NORMAL, 0, TipPacing.NORMAL_GAP_MS - 1));
        assertTrue(TipPacing.mayShow(TutorialStep.Priority.NORMAL, 0, TipPacing.NORMAL_GAP_MS));
    }

    @Test
    void theTipsLogKeepsTheLastTwentyAndEachTipOnce() {
        TutorialState state = TutorialState.EMPTY;
        for (int i = 0; i < 25; i++) {
            state = state.withTipShown("arffornia:field_guide/tip_" + i, i);
        }
        state = state.withTipShown("arffornia:field_guide/tip_10", 99);

        assertEquals(TutorialState.TIPS_LOG_SIZE, state.tipsLog().size());
        assertEquals("arffornia:field_guide/tip_10", state.tipsLog().getLast());
        assertEquals(25, state.tipsSeen().size());
        assertTrue(state.tipSeen("arffornia:field_guide/tip_0"));
    }

    @Test
    void aCategoryIsOnUntilSwitchedOff() {
        TutorialState state = TutorialState.EMPTY.withCategory("factory", false);

        assertFalse(state.categoryOn("factory"));
        assertTrue(state.categoryOn("builder"));
    }
}
