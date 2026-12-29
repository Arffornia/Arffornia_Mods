package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A camera at the origin looks along -z through a square window of 200 pixels. */
class FilmCalloutTest {
    private static final FilmCallout.Area AREA = new FilmCallout.Area(10, 10, 190, 150);
    private static final Matrix4f LENS = new Matrix4f().perspective((float) Math.toRadians(90), 1, 0.05F, 1000);

    private static List<FilmCallout.Point> outline(AABB box) {
        return FilmCallout.outline(LENS, Vec3.ZERO, box, 200, 200, AREA);
    }

    @Test
    void theOutlineGoesAroundTheThingAsItShows() {
        List<FilmCallout.Point> outline = outline(new AABB(-1, -1, -11, 1, 1, -10));

        assertEquals(4, outline.size());
        assertTrue(outline.stream().allMatch(p -> Math.abs(Math.abs(p.x() - 100) - 10) < 0.01 && Math.abs(Math.abs(p.y() - 100) - 10) < 0.01), outline.toString());
    }

    @Test
    void theOutlineOfAThingLargerThanTheScreenIsCutToTheFreeArea() {
        List<FilmCallout.Point> outline = outline(new AABB(-90, -90, -12, 90, 90, -10));

        assertTrue(!outline.isEmpty() && outline.stream().allMatch(p -> p.x() >= 10 && p.x() <= 190 && p.y() >= 10 && p.y() <= 150), outline.toString());
    }

    @Test
    void aThingBehindTheCameraHasNoOutline() {
        assertEquals(List.of(), outline(new AABB(-1, -1, 10, 1, 1, 11)));
    }

    @Test
    void aWallThatRunsPastTheCameraIsOutlinedUpToTheEdgeOfTheScreen() {
        List<FilmCallout.Point> outline = outline(new AABB(1, -1, -10, 2, 1, 10));

        assertEquals(110, outline.stream().mapToDouble(FilmCallout.Point::x).min().orElseThrow(), 0.01);
        assertEquals(190, outline.stream().mapToDouble(FilmCallout.Point::x).max().orElseThrow(), 0.01);
    }

    @Test
    void theLineFromTheCaptionStopsAtTheEdgeOfTheThing() {
        FilmCallout.Point end = FilmCallout.anchor(outline(new AABB(-1, -1, -11, 1, 1, -10)), 100, 170);

        assertEquals(100, end.x(), 0.01);
        assertEquals(110, end.y(), 0.01);
    }
}
