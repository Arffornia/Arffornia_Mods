package fr.thegostsniperfr.arffornia.client.station;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CapsuleMotionTest {
    private static final double EPS = 1.0E-9;

    @Test
    void theCapsuleStartsAtTheBaseAndDocksAtTheSummitAfterTheRiseTime() {
        assertEquals(0, CapsuleMotion.fraction(0), EPS);
        assertEquals(1, CapsuleMotion.fraction(CapsuleMotion.RISE_SECONDS), EPS);
        assertEquals(1, CapsuleMotion.fraction(CapsuleMotion.RISE_SECONDS + 5), EPS);
        assertEquals(0, CapsuleMotion.fraction(-1), EPS);
    }

    @Test
    void theClimbTakesTwelveSecondsAndTheShowEndsAfterTheFlash() {
        assertEquals(12, CapsuleMotion.RISE_SECONDS, EPS);
        assertTrue(CapsuleMotion.fraction(CapsuleMotion.RISE_SECONDS - 0.05) < 1);
        assertEquals(CapsuleMotion.RISE_SECONDS + CapsuleMotion.FLASH_SECONDS, CapsuleMotion.LIFE_SECONDS, EPS);
        assertEquals(-1, CapsuleMotion.flash(CapsuleMotion.LIFE_SECONDS), EPS);
    }

    @Test
    void theLaunchEasesInWithNoJumpInPositionOrSpeedWhenTheCruiseStarts() {
        double end = CapsuleMotion.LAUNCH_SECONDS;
        double h = 1.0E-6;

        double before = CapsuleMotion.fraction(end - h);
        double after = CapsuleMotion.fraction(end + h);
        double slopeBefore = (CapsuleMotion.fraction(end - h) - CapsuleMotion.fraction(end - 2 * h)) / h;
        double slopeAfter = (CapsuleMotion.fraction(end + 2 * h) - CapsuleMotion.fraction(end + h)) / h;

        assertEquals(before, after, 1.0E-5);
        assertEquals(slopeBefore, slopeAfter, 1.0E-4);
        assertEquals(CapsuleMotion.CRUISE, CapsuleMotion.speed(end), EPS);
    }

    @Test
    void theCapsuleAcceleratesDuringTheLaunchThenClimbsAtConstantSpeed() {
        assertTrue(CapsuleMotion.speed(0.5) < CapsuleMotion.speed(1.5));
        assertTrue(CapsuleMotion.speed(1.5) < CapsuleMotion.speed(2.9));
        assertEquals(CapsuleMotion.speed(4), CapsuleMotion.speed(11), EPS);
        assertEquals(CapsuleMotion.CRUISE * 6, CapsuleMotion.fraction(10) - CapsuleMotion.fraction(4), EPS);
    }

    @Test
    void theCapsuleNeverMovesDown() {
        double previous = 0;
        for (double t = 0; t <= CapsuleMotion.LIFE_SECONDS; t += 0.05) {
            double now = CapsuleMotion.fraction(t);
            assertTrue(now >= previous, "moved down at " + t);
            previous = now;
        }
    }

    @Test
    void theLabelShowsForFourSecondsAndTheCapsuleFadesOutOfRange() {
        assertEquals(1, CapsuleMotion.labelAlpha(2), EPS);
        assertEquals(0, CapsuleMotion.labelAlpha(CapsuleMotion.LABEL_SECONDS), EPS);
        assertEquals(1, CapsuleMotion.distanceFade(40), EPS);
        assertEquals(0, CapsuleMotion.distanceFade(CapsuleMotion.FADE_END), EPS);
        assertTrue(CapsuleMotion.distanceFade(220) > 0 && CapsuleMotion.distanceFade(220) < 1);
    }
}
