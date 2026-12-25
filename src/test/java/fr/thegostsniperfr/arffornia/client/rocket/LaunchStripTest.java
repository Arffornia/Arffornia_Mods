package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketTimeline;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Locale;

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

    private static boolean saysModule(RocketTimeline timeline, String step, boolean isFollowed, boolean isNext) {
        double from = timeline.steps().stream().filter(at -> at.name().equals(step)).findFirst().orElseThrow().from();
        return LaunchStrip.saysModule(timeline, from, isFollowed, () -> isNext);
    }

    @ParameterizedTest
    @EnumSource(RocketMotion.Grade.class)
    void saysToDeliverTheModuleFromTheReturnOfTheRocketOn(RocketMotion.Grade grade) {
        RocketTimeline timeline = RocketTimeline.of(grade.at(2));

        assertEquals(List.of("ship", "lowering", "refuel"), timeline.steps().stream().map(RocketTimeline.Step::name).filter(step -> saysModule(timeline, step, true, true)).toList());
        assertFalse(LaunchStrip.saysModule(timeline, -5, true, () -> true), "while the crane loads");
    }

    @Test
    void saysNothingOfTheModuleWhenItIsNotNextOrTheGoalLineIsOnScreen() {
        RocketTimeline timeline = RocketTimeline.of(SMALL);

        assertFalse(saysModule(timeline, "ship", true, false), "something else comes first");
        assertFalse(saysModule(timeline, "ship", false, true), "seen from the ground");
    }

    @Test
    void hidesARocketThatClimbsThroughTheTopOfThePictureOnly() {
        double top = Math.tan(Math.toRadians(35)), aspect = 16 / 9.0;

        assertTrue(LaunchStrip.isBehindStrip(40, 26, 0, top, aspect, 0.2, 2.75, 1000), "at the top, in the middle");
        assertFalse(LaunchStrip.isBehindStrip(40, 5, 0, top, aspect, 0.2, 2.75, 1000), "in the middle of the picture");
        assertFalse(LaunchStrip.isBehindStrip(40, 26, 30, top, aspect, 0.2, 2.75, 1000), "at the top, far to the side");
        assertFalse(LaunchStrip.isBehindStrip(40, 60, 0, top, aspect, 0.2, 2.75, 1000), "above the picture");
        assertFalse(LaunchStrip.isBehindStrip(-40, 26, 0, top, aspect, 0.2, 2.75, 1000), "behind the player");
    }

    @Test
    void writesTheTelemetryAsEachLanguageDoes() {
        assertEquals("0,7", LaunchStrip.altitude(0.72, Locale.FRANCE));
        assertEquals("104", LaunchStrip.altitude(104.2, Locale.ROOT));
        assertEquals("16\u00A0300", LaunchStrip.speed(16_329, Locale.FRANCE));
        assertEquals("16,300", LaunchStrip.speed(16_329, Locale.ROOT));
        assertEquals("730", LaunchStrip.speed(733, Locale.ROOT));
    }

    @Test
    void theGuidedViewLowersItsSubjectByHalfOfWhatTheStripCovers() {
        double fov = 70, middle = Math.tan(Math.toRadians(RocketCamera.tiltBelow(0.25, fov))) / Math.tan(Math.toRadians(fov) / 2);

        assertEquals(0.25, middle, 1e-6, "a quarter of half the picture is an eighth of the whole");
        assertEquals(0, RocketCamera.tiltBelow(0, fov));
    }
}
