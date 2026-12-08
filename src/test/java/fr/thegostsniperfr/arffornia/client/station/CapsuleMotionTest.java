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
    void theClimbTakesTwelveSecondsAndTheShowEndsAfterTheTrailFades() {
        assertEquals(12, CapsuleMotion.RISE_SECONDS, EPS);
        assertTrue(CapsuleMotion.fraction(CapsuleMotion.RISE_SECONDS - 0.05) < 1);
        assertEquals(CapsuleMotion.RISE_SECONDS + CapsuleMotion.TRAIL_SECONDS, CapsuleMotion.LIFE_SECONDS, EPS);
        assertEquals(-1, CapsuleMotion.flash(CapsuleMotion.LIFE_SECONDS), EPS);
    }

    @Test
    void secondsAtIsTheInverseOfTheClimb() {
        for (double t = 0.1; t < CapsuleMotion.RISE_SECONDS; t += 0.37) {
            assertEquals(t, CapsuleMotion.secondsAt(CapsuleMotion.fraction(t)), 1.0E-9, "at " + t);
        }
    }

    @Test
    void theWavePeaksAtTheCapsuleAndSpansAboutSixBlocks() {
        double climb = 213;
        double t = 6;
        double centre = CapsuleMotion.fraction(t) * climb;

        assertEquals(1, CapsuleMotion.wave(centre, climb, t), EPS);
        assertEquals(0, CapsuleMotion.wave(centre + CapsuleMotion.WAVE_HALF + 0.01, climb, t), EPS);
        assertTrue(CapsuleMotion.wave(centre + 2, climb, t) > 0.4);
    }

    @Test
    void theTrailBelowTheCapsuleFadesOutThreeSecondsAfterItPassed() {
        double climb = 213;
        double passedAt = 5;
        double height = CapsuleMotion.fraction(passedAt) * climb;

        double fresh = CapsuleMotion.wave(height, climb, passedAt + 1);
        double older = CapsuleMotion.wave(height, climb, passedAt + 2);
        double gone = CapsuleMotion.wave(height, climb, passedAt + CapsuleMotion.TRAIL_SECONDS + 0.01);

        assertTrue(fresh > older && older > 0, fresh + " then " + older);
        assertEquals(0, gone, EPS);
    }

    @Test
    void theWaveIsDarkOnceTheShowEnds() {
        assertEquals(0, CapsuleMotion.wave(213, 213, CapsuleMotion.LIFE_SECONDS), EPS);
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
