package fr.thegostsniperfr.arffornia.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FarViewTest {
    private static final float FOV = (float) Math.toRadians(70);

    /** The game's projection, with the bobbing of a walking player in it. */
    private static Matrix4f game(float far) {
        return new Matrix4f().perspective(FOV, 16 / 9F, 0.05F, far).translate(0.03F, -0.05F, 0).rotateZ(0.01F).rotateX(0.02F);
    }

    private static Vector4f seen(Matrix4f projection, float x, float y, float ahead) {
        Vector4f clip = projection.transform(new Vector4f(x, y, -ahead, 1));
        return clip.div(clip.w);
    }

    private static double windowDepth(float gameFar, double distance, float height, float ahead) {
        double from = FarView.depthFrom(gameFar);
        return from + (1 - from) * (seen(FarView.lens(game(gameFar), distance), 0, height, ahead).z + 1) / 2;
    }

    @ParameterizedTest
    @CsvSource({"200, 60", "500, 300", "1024, 1300"})
    void aFarRocketStaysAtItsPlaceOnTheScreen(float ahead, float height) {
        Matrix4f game = game(640);

        Vector4f there = seen(game, 40, height, ahead), drawn = seen(FarView.lens(game, ahead), 40, height, ahead);

        assertEquals(there.x, drawn.x, 1e-4);
        assertEquals(there.y, drawn.y, 1e-4);
    }

    @ParameterizedTest
    @ValueSource(floats = {200, 500, 1024})
    void theWholeClimbIsBetweenTheNearAndTheFarPlane(float distance) {
        Matrix4f lens = FarView.lens(game(256), distance);

        for (float ahead : new float[] {distance * 0.7F, distance, (float) Math.hypot(distance + 200, FarView.HIGHEST)}) {
            float depth = seen(lens, 0, 0, ahead).z;
            assertTrue(depth > -1 && depth < 1, "at " + ahead + ": " + depth);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 4, 10, 16, 32})
    void theLandHidesAFarRocketAtAnyViewDistance(int chunks) {
        float viewDistance = chunks * 16, gameFar = viewDistance * 4;
        double corner = viewDistance * Math.sqrt(2);

        double land = (seen(new Matrix4f().perspective(FOV, 1, 0.05F, gameFar), 0, 0, (float) corner).z + 1.0) / 2;

        assertTrue(windowDepth(gameFar, 170, 0, 170) > land);
    }

    @Test
    void nearerPartsOfAFarRocketHideTheOthers() {
        double front = windowDepth(640, 1024, 0, 1022), back = windowDepth(640, 1024, 0, 1026);

        assertTrue(back - front > 1.0 / (1 << 24), "one step of a 24-bit depth buffer at least, got " + (back - front));
        assertTrue(back < 1);
    }

    @ParameterizedTest
    @CsvSource({"0, 0, 100, AHEAD", "0, -100, 0, RIGHT", "0, 100, 0, LEFT", "0, 0, -100, BEHIND", "90, -100, 0, AHEAD", "-170, 10, -100, AHEAD", "3690, -100, 0, AHEAD", "30, 0, 100, AHEAD"})
    void theHintSaysWhichWayToTurn(float yaw, double dx, double dz, FarView.Side side) {
        assertEquals(side, FarView.side(yaw, dx, dz));
    }

    @Test
    void aFlightWithoutBoostersEndsWithItsTrailAndNeverShowsTheShipComeBack() {
        RocketMotion.Timing timing = Grade.ORDINARY.at(0);

        assertFalse(FarView.isShown(timing, timing.ignition - 0.1));
        assertTrue(FarView.isShown(timing, timing.liftoff + 5));
        assertFalse(FarView.isShown(timing, timing.shipCaught - 18));
    }

    @Test
    void theSmokeOfAFlightWithoutBoostersIsGoneWhenItEnds() {
        for (Grade grade : Grade.values()) {
            RocketMotion.Timing timing = grade.at(0);

            assertEquals(0, RocketSmoke.flight(timing, 1200).alive(FarView.lastSecond(timing)), grade.name());
        }
    }

    @Test
    void theBoostersAreSeenUntilTheirLanding() {
        RocketMotion.Timing timing = Grade.STAGE.at(2);

        assertTrue(FarView.isShown(timing, RocketMotion.caught(timing, 1)));
        assertFalse(FarView.isShown(timing, RocketMotion.caught(timing, -1) + 0.1));
    }

    @Test
    void theRangeIsHorizontal() {
        assertTrue(FarView.isInRange(FarView.RANGE, 0));
        assertFalse(FarView.isInRange(FarView.RANGE, 100));
    }

    @ParameterizedTest
    @ValueSource(ints = {200, 500, 1000})
    void theSmokeStartsAboveTheHorizonAndIsWholeWellUnderTheTopOfTheClimb(int distance) {
        float from = FarView.smokeFrom(10, distance), whole = FarView.smokeWhole(10, distance);

        assertTrue(from > 10, "above the eye, so above the horizon: " + from);
        assertTrue(whole > from && whole < FarView.HIGHEST / 4, "whole at " + whole);
    }

    @Test
    void theCloudOnTheGroundIsNotDrawnForAnEyeBelowTheSite() {
        assertEquals(24, FarView.smokeFrom(-100, 200));
    }

    @ParameterizedTest
    @CsvSource({"70, 1.78", "110, 1.78", "110, 2.37"})
    void aRocketInACornerOfAWidePictureIsNotCut(float degrees, float aspect) {
        float up = (float) Math.tan(Math.toRadians(degrees / 2)), right = up * aspect, ahead = (float) (1000 / Math.sqrt(1 + up * up + right * right));

        float depth = seen(FarView.lens(new Matrix4f().perspective((float) Math.toRadians(degrees), aspect, 0.05F, 640), 1000), right * ahead, up * ahead, ahead).z;

        assertTrue(depth > -1 && depth < 1, "at " + depth);
    }

    @ParameterizedTest
    @CsvSource({"false, 500, true", "true, 100, false", "false, 5000, false"})
    void theFarRocketGivesWayToTheSiteAndEndsWithTheRange(boolean hasSite, double blocks, boolean isExpected) {
        assertEquals(isExpected, FarView.isFromAfar(hasSite, blocks, 0));
    }
}
