package fr.thegostsniperfr.arffornia.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveLevelTest {
    private static final int FRAME_MS = 16;

    private final LiveLevel level = new LiveLevel();
    private long now = 1_000;

    private float run(boolean isOn, long millis) {
        for (long end = now + millis; now < end; now += FRAME_MS) {
            level.update(isOn, now);
        }
        return level.level();
    }

    @Test
    void aFireThatAlreadyBurnsShowsInFullFromTheFirstFrame() {
        assertEquals(1, level.update(true, now));
    }

    @Test
    void aFireStaysInFullForAsLongAsItBurns() {
        assertEquals(1, run(true, 60_000));
    }

    @Test
    void theEmptyTickBetweenTwoPiecesOfCoalDoesNotShow() {
        run(true, 1_000);

        assertEquals(1, run(false, 100));
    }

    @Test
    void aFireThatGoesOutDiesDownSoftly() {
        run(true, 1_000);

        float dying = run(false, LiveLevel.HOLD_MS + LiveLevel.FADE_MS / 2);

        assertEquals(0.5F, dying, 0.1F);
    }

    @Test
    void aFireThatWentOutIsGoneAfterTheFade() {
        run(true, 1_000);

        assertEquals(0, run(false, LiveLevel.HOLD_MS + LiveLevel.FADE_MS + 2 * FRAME_MS));
    }

    @Test
    void aFireLitAgainWhileItDiesComesBackFromWhereItWas() {
        run(true, 1_000);
        float dying = run(false, LiveLevel.HOLD_MS + LiveLevel.FADE_MS / 2);

        float next = level.update(true, now);

        assertTrue(next >= dying && next < 1, dying + " then " + next);
    }

    @Test
    void aMachineOutOfSightWhileItStoppedIsOffWhenSeenAgain() {
        level.update(true, now);

        assertEquals(0, level.update(false, now + 60_000));
    }

    @Test
    void theFlickerStaysInItsRange() {
        for (float t = 0; t < 100; t += 0.01F) {
            float flicker = LiveLevel.flicker(t);
            assertTrue(flicker >= 0 && flicker <= 1, "at " + t + ": " + flicker);
        }
    }
}
