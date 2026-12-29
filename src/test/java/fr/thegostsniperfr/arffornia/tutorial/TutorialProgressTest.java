package fr.thegostsniperfr.arffornia.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorialProgressTest {
    private static TutorialProgress inProgressAt(String step) {
        return TutorialProgress.NOT_STARTED.begin(1, "arrival", 100).atStep(step);
    }

    @Test
    void beginStartsAtTheFirstStepAndCountsAnAttempt() {
        TutorialProgress started = TutorialProgress.NOT_STARTED.begin(3, "arrival", 100);

        assertEquals(new TutorialProgress(TutorialStatus.IN_PROGRESS, "arrival", 3, 100, 0, 1, false, false), started);
    }

    @Test
    void leaveThenResumeKeepsTheCheckpoint() {
        TutorialProgress paused = inProgressAt("deliver").paused();

        TutorialProgress resumed = paused.begin(1, "arrival", 200);

        assertEquals(TutorialStatus.IN_PROGRESS, resumed.status());
        assertEquals("deliver", resumed.step());
        assertEquals(1, resumed.attempts());
    }

    @Test
    void replayStartsAtTheFirstStepAndKeepsTheRewardFlag() {
        TutorialProgress completed = inProgressAt("launch").withRewarded().completed(300);

        TutorialProgress replay = completed.begin(2, "arrival", 400);

        assertEquals("arrival", replay.step());
        assertTrue(replay.rewarded());
        assertEquals(2, replay.attempts());
        assertEquals(2, replay.version());
    }

    @Test
    void skipAllWorksFromInProgressAndPausedOnly() {
        assertEquals(TutorialStatus.SKIPPED, inProgressAt("deliver").skipped().status());
        assertEquals(TutorialStatus.SKIPPED, inProgressAt("deliver").paused().skipped().status());
        TutorialProgress completed = inProgressAt("launch").completed(300);
        assertSame(completed, completed.skipped());
    }

    @Test
    void aLessonIsPutOffEvenWhenNeverStarted() {
        assertEquals(TutorialStatus.SKIPPED, TutorialProgress.NOT_STARTED.putOff().status());
        assertSame(TutorialProgress.NOT_STARTED, TutorialProgress.NOT_STARTED.skipped());
    }

    @Test
    void aSkippedTutorialCanBeBegunAgain() {
        TutorialProgress again = inProgressAt("deliver").skipped().begin(1, "arrival", 500);

        assertEquals(TutorialStatus.IN_PROGRESS, again.status());
        assertEquals("arrival", again.step());
    }

    @Test
    void transitionsTheDiagramDoesNotAllowChangeNothing() {
        assertSame(TutorialProgress.NOT_STARTED, TutorialProgress.NOT_STARTED.paused());
        assertSame(TutorialProgress.NOT_STARTED, TutorialProgress.NOT_STARTED.completed(1));
        TutorialProgress paused = inProgressAt("deliver").paused();
        assertSame(paused, paused.completed(1));
    }

    @Test
    void resetKeepsTheRewardFlagUnlessAsked() {
        TutorialProgress rewarded = inProgressAt("launch").withRewarded().completed(300);

        assertTrue(rewarded.reset(false).rewarded());
        assertFalse(rewarded.reset(true).rewarded());
        assertEquals(TutorialStatus.NOT_STARTED, rewarded.reset(false).status());
    }
}
