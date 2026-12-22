package fr.thegostsniperfr.arffornia.client.screen.smelter;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArrivalCameraTest {
    private static final float W = 640;
    private static final float H = 360;
    private static final float FOV = 70;
    private static final Vector3f PIVOT = new Vector3f(0, 1.3F, 0);
    private static final Quaternionf GUI_TURN = new Quaternionf().rotationX((float) Math.toRadians(24)).rotateY((float) Math.toRadians(-24));
    private static final float GUI_SCALE = 50;
    private static final float GUI_CX = 300;
    private static final float GUI_CY = 140;
    private static final Vector3f[] CORNERS = {new Vector3f(-1.5F, 0, -1.5F), new Vector3f(1.5F, 3, 1.5F), new Vector3f(-1.2F, 2.4F, 1.6F),
            new Vector3f(1.7F, 0.2F, -1.1F)};

    /** A world camera {@code distance} blocks from the model's middle, turned by {@code yaw} around it and looking down {@code pitch}. */
    private static ArrivalCamera camera(float yaw, float pitch, float distance, float lookOff) {
        Quaternionf worldTurn = new Quaternionf().rotationX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw));
        Vector3f origin = worldTurn.transform(new Vector3f(PIVOT).negate()).add(lookOff, 0, -distance);
        return new ArrivalCamera(worldTurn, origin, focal(), W, H, GUI_TURN, PIVOT, GUI_SCALE, GUI_CX, GUI_CY);
    }

    private static float focal() {
        return H / 2 / (float) Math.tan(Math.toRadians(FOV) / 2);
    }

    @ParameterizedTest
    @CsvSource({"0, 20, 5, 0", "150, -30, 3.5, 0.6", "-90, 60, 8, -1", "180, 0, 4, 0.2"})
    void theFirstFrameIsTheWorldCamerasPicture(float yaw, float pitch, float distance, float lookOff) {
        ArrivalCamera camera = camera(yaw, pitch, distance, lookOff).at(0);
        Quaternionf worldTurn = new Quaternionf().rotationX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw));
        Vector3f origin = worldTurn.transform(new Vector3f(PIVOT).negate()).add(lookOff, 0, -distance);

        for (Vector3f corner : CORNERS) {
            Vector3f view = worldTurn.transform(new Vector3f(corner)).add(origin);
            float x = W / 2 + focal() * view.x / -view.z;
            float y = H / 2 - focal() * view.y / -view.z;

            Vector3f drawn = camera.project(corner, new Vector3f());

            assertEquals(x, drawn.x, 0.01);
            assertEquals(y, drawn.y, 0.01);
        }
    }

    @ParameterizedTest
    @CsvSource({"0, 20, 5, 0", "150, -30, 3.5, 0.6", "-90, 60, 8, -1"})
    void theLastFrameIsTheScreensFramingToWithinHalfAPixel(float yaw, float pitch, float distance, float lookOff) {
        ArrivalCamera camera = camera(yaw, pitch, distance, lookOff).at(1);

        for (Vector3f corner : CORNERS) {
            Vector3f flat = GUI_TURN.transform(new Vector3f(corner).sub(PIVOT));

            Vector3f drawn = camera.project(corner, new Vector3f());

            assertEquals(GUI_CX + GUI_SCALE * flat.x, drawn.x, 0.5);
            assertEquals(GUI_CY - GUI_SCALE * flat.y, drawn.y, 0.5);
            assertEquals(ArrivalCamera.DEPTH + GUI_SCALE * flat.z, drawn.z, 1);
        }
    }

    @ParameterizedTest
    @CsvSource({"0, 20, 5, 0", "150, -30, 3.5, 0.6"})
    void nearerPointsAreDrawnInFrontAllTheWay(float yaw, float pitch, float distance, float lookOff) {
        ArrivalCamera camera = camera(yaw, pitch, distance, lookOff);
        for (float k = 0; k <= 1; k += 0.1F) {
            camera.at(k);
            Vector3f near = camera.model.transformPosition(new Vector3f(CORNERS[1]), new Vector3f());
            Vector3f far = camera.model.transformPosition(new Vector3f(CORNERS[0]), new Vector3f());
            Vector3f nearDrawn = camera.project(CORNERS[1], new Vector3f());
            Vector3f farDrawn = camera.project(CORNERS[0], new Vector3f());

            assertEquals(near.z > far.z, nearDrawn.z > farDrawn.z, "at " + k);
        }
    }

    @ParameterizedTest
    @CsvSource({"0, 20, 5, 0", "150, -30, 3.5, 0.6"})
    void theLastFrameShadesLikeTheScreensOwnPose(float yaw, float pitch, float distance, float lookOff) {
        PoseStack screen = new PoseStack();
        screen.scale(GUI_SCALE, -GUI_SCALE, GUI_SCALE);
        screen.mulPose(GUI_TURN);

        Matrix3f normal = camera(yaw, pitch, distance, lookOff).at(1).normal;

        Vector3f probe = new Vector3f(0.3F, 0.8F, -0.5F).normalize();
        Vector3f expected = screen.last().normal().transform(new Vector3f(probe));
        Vector3f actual = normal.transform(new Vector3f(probe));
        assertEquals(expected.x, actual.x, 1e-4);
        assertEquals(expected.y, actual.y, 1e-4);
        assertEquals(expected.z, actual.z, 1e-4);
    }
}
