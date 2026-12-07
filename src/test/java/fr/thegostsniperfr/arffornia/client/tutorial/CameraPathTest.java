package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraPathTest {
    private static final List<Vec3> ARRIVAL = List.of(new Vec3(17.5, 14.5, 33.5), new Vec3(17.5, 11.5, 24.5), new Vec3(17.5, 9.5, 18.5));
    private static final List<Vec3> BENT = List.of(new Vec3(0, 10, 0), new Vec3(20, 8, 3), new Vec3(22, 6, 25), new Vec3(5, 5, 30));

    @Test
    void path_starts_and_ends_on_the_first_and_last_points() {
        CameraPath path = new CameraPath(BENT, null);

        assertTrue(path.at(0).distanceTo(BENT.get(0)) < 1e-6);
        assertTrue(path.at(1).distanceTo(BENT.get(3)) < 1e-6);
    }

    @Test
    void path_moves_at_the_same_speed_across_points_of_uneven_spacing() {
        CameraPath path = new CameraPath(ARRIVAL, null);
        int steps = 400;
        double expected = path.length() / steps;

        double worst = 0;
        for (int i = 1; i <= steps; i++) {
            double step = path.at(i / (double) steps).distanceTo(path.at((i - 1) / (double) steps));
            worst = Math.max(worst, Math.abs(step - expected) / expected);
        }

        assertTrue(worst < 0.02, "step length varies by " + worst);
    }

    @Test
    void view_never_turns_more_than_a_few_degrees_between_two_frames_at_60_fps() {
        CameraPath path = new CameraPath(BENT, null);
        int frames = 8 * 60;

        float worst = 0;
        float[] previous = CameraPath.rotation(path.at(0), path.focus(0));
        for (int i = 1; i <= frames; i++) {
            double u = CameraPath.ease(i / (double) frames);
            float[] now = CameraPath.rotation(path.at(u), path.focus(u));
            worst = Math.max(worst, Math.abs(wrap(now[0] - previous[0])));
            worst = Math.max(worst, Math.abs(now[1] - previous[1]));
            previous = now;
        }

        assertTrue(worst < 2.5f, "largest turn between frames: " + worst);
    }

    @Test
    void ease_starts_and_ends_at_rest() {
        double h = 1e-4;

        assertEquals(0, (CameraPath.ease(h) - CameraPath.ease(0)) / h, 1e-3);
        assertEquals(0, (CameraPath.ease(1) - CameraPath.ease(1 - h)) / h, 1e-3);
    }

    @Test
    void look_at_target_points_the_view_down_towards_it() {
        float[] rotation = CameraPath.rotation(new Vec3(0, 10, 0), new Vec3(0, 0, 10));

        assertEquals(0, rotation[0], 1e-3);
        assertEquals(45, rotation[1], 1e-3);
    }

    private static float wrap(float degrees) {
        float d = degrees % 360;
        return d > 180 ? d - 360 : d < -180 ? d + 360 : d;
    }
}
