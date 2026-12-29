package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TitlePlateTest {
    private static final float W = TitleLayout.PLATE_W, H = TitleLayout.PLATE_H;

    private static final class Recorder extends TitlePen {
        private final List<float[]> corners = new ArrayList<>();

        private Recorder() {
            k = 1;
        }

        @Override
        void triangle(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2) {
            corners.addAll(List.of(new float[] { x0, y0 }, new float[] { x1, y1 }, new float[] { x2, y2 }));
        }

        @Override
        void quad(int id, float[] xy, float u0, float v0, float u1, float v1, float alpha) {}

        @Override
        void text(String text, String family, float size, float min, float x, float y, int argb, Align align, float tracking, int shadow) {}
    }

    /** Corners that are not a number, or further than the soft edge outside the hexagon {@code margin} wider than the plate. */
    private static long strays(Recorder pen, float margin) {
        return pen.corners.stream().filter(c -> {
            float x = Math.abs(c[0]), y = Math.abs(c[1]);
            return !(y <= H / 2 + margin + 1 && x <= W / 2 + margin * 1.118f - y / 2 + 1);
        }).count();
    }

    @ParameterizedTest
    @ValueSource(floats = { -8, -2, 0 })
    void staysInsideItsHexagonWhileItArrivesWithoutThickness(float depth) {
        Recorder pen = new Recorder();

        new TitlePlate(pen, 0, 0, W, H, 1, TitlePlate.Look.CHOSEN).base(depth);

        assertEquals(0, strays(pen, 0));
    }

    @ParameterizedTest
    @ValueSource(floats = { -8, -2, 0 })
    void keepsTheKeyboardMarkAroundThePlateWhileItArrives(float depth) {
        Recorder pen = new Recorder();

        new TitlePlate(pen, 0, 0, W, H, 1, TitlePlate.Look.CHOSEN).ring(depth, 0xffffffff);

        assertEquals(0, strays(pen, 3));
    }
}
