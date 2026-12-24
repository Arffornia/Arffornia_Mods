package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LaunchStripTest {
    private static final RocketMotion.Timing SMALL = RocketMotion.Grade.ORDINARY.at(0);

    @Test
    void countsToTheLiftOffThenToTheReturnThenToTheNextLaunch() {
        assertEquals(SMALL.liftoff + 8, LaunchStrip.secondsLeft(SMALL, -8));
        assertEquals(SMALL.seated() - SMALL.liftoff, LaunchStrip.secondsLeft(SMALL, SMALL.liftoff));
        assertEquals(5, LaunchStrip.secondsLeft(SMALL, SMALL.end - 5));
    }
}
