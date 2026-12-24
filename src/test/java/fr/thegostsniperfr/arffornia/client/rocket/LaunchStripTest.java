package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LaunchStripTest {
    private static final RocketMotion.Timing SMALL = RocketMotion.Grade.ORDINARY.at(0);

    @Test
    void countsToTheLiftOffThenToTheReturnThenToTheNextLaunch() {
        assertEquals(new LaunchStrip.Countdown("liftoff_in", SMALL.liftoff + 8), LaunchStrip.countdown(SMALL, -8));
        assertEquals(new LaunchStrip.Countdown("back_in", SMALL.seated() - SMALL.liftoff), LaunchStrip.countdown(SMALL, SMALL.liftoff));
        assertEquals(new LaunchStrip.Countdown("ready_in", 5), LaunchStrip.countdown(SMALL, SMALL.end - 5));
    }
}
