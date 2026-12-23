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
                String moment = v[0] + " " + v[1];
                if (!moment.equals(shown)) {
                    RocketMotion.pose(pose, RocketMotion.Grade.values()[Integer.parseInt(v[0])], Double.parseDouble(v[1]), Double.parseDouble(v[2]), 0);
                    shown = moment;
                }
                RocketBone bone;
                try {
                    bone = RocketBone.byName(v[3]);
                } catch (IllegalArgumentException melted) {
                    continue;
                }
                boolean visible = v[10].equals("1");
                if (visible != pose.get(bone, RocketPose.SHOWN) > 0) {
                    wrong.add(bone + " shown at " + moment);
                }
                for (int c = 0; visible && c < 6; c++) {
                    double expected = Double.parseDouble(v[4 + c]);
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
            for (int cap : List.of(1200, 3600, 9000)) {
                RocketSmoke smoke = RocketSmoke.flight(grade, cap);

                assertTrue(smoke.peak <= cap, grade + " " + cap + ": " + smoke.peak);
            }
        }
    }

    @Test
    void theDrawnRangeHoldsEveryPuffAlive() {
        RocketSmoke smoke = RocketSmoke.flight(RocketMotion.Grade.GOAL, 3600);

        for (double t = 0; t < 330; t += 0.7) {
            int alive = 0;
            for (int i = 0; i < smoke.count; i++) {
                double age = t - smoke.puffs[i * RocketSmoke.STRIDE + 3];
                alive += age >= 0 && age < smoke.puffs[i * RocketSmoke.STRIDE + 7] ? 1 : 0;
            }
            assertEquals(alive, smoke.alive(t), "at " + t);
        }
    }
}
