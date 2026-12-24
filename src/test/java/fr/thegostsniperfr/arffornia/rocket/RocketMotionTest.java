package fr.thegostsniperfr.arffornia.rocket;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketMotionTest {
    @Test
    void everyPoseMatchesTheConceptPage() throws IOException {
        Set<String> wrong = new TreeSet<>();
        RocketPose pose = new RocketPose();
        String shown = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/rocket/motion.txt")), StandardCharsets.UTF_8))) {
            for (String line : (Iterable<String>) reader.lines()::iterator) {
                String[] v = line.split(" ");
                String moment = v[0] + " " + v[1] + " " + v[2];
                if (!moment.equals(shown)) {
                    RocketMotion.Timing timing = RocketMotion.Grade.values()[Integer.parseInt(v[1])].at(Integer.parseInt(v[0]));
                    RocketMotion.pose(pose, timing, Double.parseDouble(v[2]), RocketMotion.even(timing.level, Double.parseDouble(v[3])), 0);
                    shown = moment;
                }
                RocketBone bone = RocketBone.byName(v[4]);
                boolean visible = v[11].equals("1");
                if (visible != pose.get(bone, RocketPose.SHOWN) > 0) {
                    wrong.add(bone + " shown at " + moment);
                }
                for (int c = 0; visible && c < 6; c++) {
                    double expected = Double.parseDouble(v[5 + c]);
                    if (Math.abs(expected - pose.get(bone, c)) > 0.01 + Math.abs(expected) * 1e-4) {
                        wrong.add(bone + " channel " + c + " at " + moment + ": " + expected + " but " + pose.get(bone, c));
                    }
                }
            }
        }
        assertEquals(Set.of(), wrong);
    }

    @Test
    void smokeNeverGoesOverItsCap() {
        for (RocketMotion.Grade grade : RocketMotion.Grade.values()) {
            for (RocketSite.Level level : RocketSite.LEVELS) {
                for (int cap : List.of(1200, 3600, 9000)) {
                    RocketSmoke smoke = RocketSmoke.flight(grade.at(level.index()), cap);

                    assertTrue(smoke.peak <= cap, grade + " " + level.index() + " " + cap + ": " + smoke.peak);
                }
            }
        }
    }

    @Test
    void theDrawnRangeHoldsEveryPuffAlive() {
        RocketSmoke smoke = RocketSmoke.flight(RocketMotion.Grade.GOAL.at(2), 3600);

        for (double t = 0; t < 330; t += 0.7) {
            int alive = 0;
            for (int i = 0; i < smoke.count; i++) {
                double age = t - smoke.puffs[i * RocketSmoke.STRIDE + 3];
                alive += age >= 0 && age < smoke.puffs[i * RocketSmoke.STRIDE + 7] ? 1 : 0;
            }
            assertEquals(alive, smoke.alive(t), "at " + t);
        }
    }

    @Test
    void theGridFinsStayFoldedUntilTheBoosterIsUpright() {
        RocketMotion.Timing timing = RocketMotion.Grade.GOAL.at(2);
        RocketPose pose = new RocketPose();

        RocketMotion.pose(pose, timing, timing.separation + RocketMotion.UPRIGHT[1], RocketMotion.even(timing.level, 0), 0);
        assertEquals(0, pose.get(RocketBone.GRIDFIN_R0, RocketPose.TURN_X), 0.01);

        RocketMotion.pose(pose, timing, timing.separation + RocketMotion.UPRIGHT[1] + 2, RocketMotion.even(timing.level, 0), 0);
        assertEquals(88, pose.get(RocketBone.GRIDFIN_R0, RocketPose.TURN_X), 0.01);
    }

    @Test
    void theColdVapourWaitsForTheFirstItems() {
        RocketMotion.Timing timing = RocketMotion.Grade.ORDINARY.at(0);
        RocketPose pose = new RocketPose();

        RocketMotion.pose(pose, timing, -100, RocketMotion.even(timing.level, 0), 0);
        assertEquals(0, pose.vent);

        RocketMotion.pose(pose, timing, -100, RocketMotion.even(timing.level, 0.2), 0);
        assertTrue(pose.vent > 0.3);
    }
}
