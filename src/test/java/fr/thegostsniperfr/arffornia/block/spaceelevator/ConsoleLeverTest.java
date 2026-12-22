package fr.thegostsniperfr.arffornia.block.spaceelevator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleLeverTest {
    @Test
    void restsAtItsTiltBeforeALaunch() {
        assertEquals(ConsoleLever.REST_DEGREES, ConsoleLever.lean(-1));
    }

    @Test
    void restsAtItsTiltWhenNoLaunchWasEverSeen() {
        assertEquals(ConsoleLever.REST_DEGREES, ConsoleLever.lean(Double.NaN));
    }

    @Test
    void reachesTheLaunchPositionWellUnderASecond() {
        assertTrue(ConsoleLever.THROW_TICKS < 20);

        assertEquals(ConsoleLever.LAUNCH_DEGREES, ConsoleLever.lean(ConsoleLever.THROW_TICKS));
    }

    @Test
    void throwsSmoothlyWithoutJumpingBetweenFrames() {
        float previous = ConsoleLever.lean(0);
        float largestStep = 0;
        for (double t = 0.05; t <= ConsoleLever.DURATION_TICKS + 1; t += 0.05) {
            float now = ConsoleLever.lean(t);
            largestStep = Math.max(largestStep, Math.abs(now - previous));
            previous = now;
        }

        assertTrue(largestStep < 0.6F, "largest step per 1/20 tick was " + largestStep);
    }

    @Test
    void easesInAndOut() {
        float start = Math.abs(ConsoleLever.lean(0.1) - ConsoleLever.lean(0));
        float middle = Math.abs(ConsoleLever.lean(ConsoleLever.THROW_TICKS / 2.0 + 0.1) - ConsoleLever.lean(ConsoleLever.THROW_TICKS / 2.0));

        assertTrue(start * 10 < middle, "start step " + start + ", middle step " + middle);
    }

    @Test
    void comesBackToRestAfterTheCapsuleLeaves() {
        assertEquals(ConsoleLever.REST_DEGREES, ConsoleLever.lean(ConsoleLever.DURATION_TICKS));
    }

    @Test
    void staysAtRestUntilItIsThrown() {
        assertEquals(ConsoleLever.REST_DEGREES, new ConsoleLever().leanAt(5000));
    }

    @Test
    void swingsFromTheTickItIsThrown() {
        ConsoleLever lever = new ConsoleLever();

        lever.throwAt(5000);

        assertEquals(ConsoleLever.LAUNCH_DEGREES, lever.leanAt(5000 + ConsoleLever.THROW_TICKS));
    }

    @Test
    void swingsAgainAtTheNextLaunch() {
        ConsoleLever lever = new ConsoleLever();
        lever.throwAt(5000);

        lever.throwAt(6000);

        assertEquals(ConsoleLever.LAUNCH_DEGREES, lever.leanAt(6000 + ConsoleLever.THROW_TICKS));
    }
}
