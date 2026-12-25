package fr.thegostsniperfr.arffornia.rocket;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketTelemetryTest {
    private static final double TICK = 0.05;

    @ParameterizedTest
    @EnumSource(RocketMotion.Grade.class)
    void startsAndEndsAtRestOnTheGround(RocketMotion.Grade grade) {
        for (RocketSite.Level level : RocketSite.LEVELS) {
            RocketMotion.Timing timing = grade.at(level.index());

            for (double still : new double[] {timing.liftoff, timing.shipCaught}) {
                assertEquals(0, RocketTelemetry.at(timing, still).kilometres(), 1e-6);
                assertEquals(0, RocketTelemetry.at(timing, still).kilometresPerHour(), 1e-6);
            }
            assertTrue(RocketTelemetry.at(timing, timing.liftoff + 1).kilometres() < 0.05, "a second after the lift-off it is still beside the tower");
        }
    }

    @ParameterizedTest
    @EnumSource(RocketMotion.Grade.class)
    void goesUpOnceAndComesDownOnceAtTheSpeedItSays(RocketMotion.Grade grade) {
        for (RocketSite.Level level : RocketSite.LEVELS) {
            RocketMotion.Timing timing = grade.at(level.index());
            double middle = (timing.liftoff + timing.shipCaught) / 2;
            for (double at = timing.liftoff; at < timing.shipCaught - TICK; at += TICK) {
                RocketTelemetry now = RocketTelemetry.at(timing, at), next = RocketTelemetry.at(timing, at + TICK);
                double climbed = next.kilometres() - now.kilometres(), fastest = Math.max(now.kilometresPerHour(), next.kilometresPerHour()) / 3600;

                assertTrue(at + TICK > middle && at < middle || climbed > 0 == at < middle, "one way up, one way down, at " + at);
                assertTrue(Math.abs(climbed) <= fastest * TICK * 1.01, "never climbs faster than it flies, at " + at);
                assertTrue(Math.abs(next.kilometresPerHour() - now.kilometresPerHour()) < 150, "no jump of the speed, at " + at);
            }
        }
    }
}
