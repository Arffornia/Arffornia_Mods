package fr.thegostsniperfr.arffornia.rocket;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketTimelineTest {
    private static List<String> names(RocketMotion.Grade grade, int level) {
        return RocketTimeline.of(grade.at(level)).steps().stream().map(RocketTimeline.Step::name).toList();
    }

    @Test
    void namesTheBoostersOnlyWhenTheyFly() {
        assertEquals(List.of("countdown", "ascent", "ship", "lowering", "refuel"), names(RocketMotion.Grade.ORDINARY, 2));
        assertEquals(List.of("countdown", "ascent", "boosters", "ship", "lowering", "refuel"), names(RocketMotion.Grade.STAGE, 2));
    }

    @Test
    void coversEveryFlightWithoutAGapOrAnEmptyStep() {
        for (RocketMotion.Grade grade : RocketMotion.Grade.values()) {
            for (RocketSite.Level level : RocketSite.LEVELS) {
                double at = 0;
                for (RocketTimeline.Step step : RocketTimeline.of(grade.at(level.index())).steps()) {
                    assertEquals(at, step.from(), grade + " " + step.name());
                    assertTrue(step.until() > step.from(), grade + " level " + level.index() + ": " + step.name() + " lasts nothing");
                    at = step.until();
                }
                assertEquals(grade.at(level.index()).end, at);
            }
        }
    }

    @Test
    void staysOnTheFirstStepWhileTheCraneLoads() {
        RocketTimeline timeline = RocketTimeline.of(RocketMotion.Grade.GOAL.at(0));

        assertEquals(0, timeline.index(-20));
        assertEquals(0, timeline.progress(0, -20));
    }
}
