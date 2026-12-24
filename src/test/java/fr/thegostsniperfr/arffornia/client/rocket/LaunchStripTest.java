package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchStripTest {
    private static final RocketMotion.Timing SMALL = RocketMotion.Grade.ORDINARY.at(0);

    @Test
    void countsToTheLiftOffThenToTheReturnThenToTheNextLaunch() {
        assertEquals(SMALL.liftoff + 8, LaunchStrip.secondsLeft(SMALL, -8));
        assertEquals(SMALL.seated() - SMALL.liftoff, LaunchStrip.secondsLeft(SMALL, SMALL.liftoff));
        assertEquals(5, LaunchStrip.secondsLeft(SMALL, SMALL.end - 5));
    }

    @Test
    void hidesARocketThatClimbsThroughTheTopOfThePictureOnly() {
        double top = Math.tan(Math.toRadians(35)), aspect = 16 / 9.0;

        assertTrue(LaunchStrip.isBehindStrip(40, 26, 0, top, aspect, 2.75, 1000), "at the top, in the middle");
        assertFalse(LaunchStrip.isBehindStrip(40, 5, 0, top, aspect, 2.75, 1000), "in the middle of the picture");
        assertFalse(LaunchStrip.isBehindStrip(40, 26, 30, top, aspect, 2.75, 1000), "at the top, far to the side");
        assertFalse(LaunchStrip.isBehindStrip(40, 60, 0, top, aspect, 2.75, 1000), "above the picture");
        assertFalse(LaunchStrip.isBehindStrip(-40, 26, 0, top, aspect, 2.75, 1000), "behind the player");
    }
}
