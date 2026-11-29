package fr.thegostsniperfr.arffornia.client.screen.title;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The yellow splash (spec 007 D14, D15): vanilla's tilt, pulse and length scale, fitted into the free area between the
 * wordmark and the hex menu so that no MOTD, however long, touches them. Long lines wrap (up to {@value #MAX_LINES}
 * lines) and shrink; the size is fitted at the top of the pulse, so the pulse never pushes the text out. Sizes are in
 * the screen's 1920x1080 design pixels, so the fit holds at every GUI scale and window size.
 */
public final class SplashLayout {
    static final int MAX_WIDTH = 380;
    static final int MAX_LINES = 3;
    static final int MAX_WORD = 16;
    static final float ANGLE_DEGREES = 20;
    static final float LINE_HEIGHT = 9.5f, GLYPH_HEIGHT = 9;
    /** Design pixels of glyph height under which a longer line is wrapped once more. */
    static final float COMFORTABLE_GLYPH = 20;
    /** The GUI scale Minecraft picks at 1920x1080; vanilla's splash scale is in GUI pixels. */
    static final int DESIGN_GUI_SCALE = 4;
    private static final float PULSE_MAX = 1.8f;
    private static final double COS = Math.cos(Math.toRadians(ANGLE_DEGREES)), SIN = Math.sin(Math.toRadians(ANGLE_DEGREES));

    /** {@code scale} is design pixels per font pixel, pulse included; {@code width} x {@code height} bounds the tilted text at the pulse's peak. */
    public record Layout(List<String> lines, float scale, float width, float height) {}

    private SplashLayout() {}

    public static float pulse(long millis) {
        return PULSE_MAX - Math.abs((float) Math.sin((millis % 1000L) / 1000f * Math.PI * 2)) * 0.1f;
    }

    /** {@code motd} cut at the spaces that make {@code count} lines with the narrowest widest line. */
    static List<String> lines(String motd, int count, ToIntFunction<String> fontWidth) {
        List<String> words = words(motd);
        if (count <= 1 || words.size() < count) return List.of(String.join(" ", words));
        List<String> best = null;
        int bestWidth = Integer.MAX_VALUE;
        int n = words.size();
        for (int i = 1; i < n; i++) {
            for (int j = count == 3 ? i + 1 : n; j <= n; j++) {
                List<String> candidate = count == 3
                        ? List.of(join(words, 0, i), join(words, i, j), join(words, j, n))
                        : List.of(join(words, 0, i), join(words, i, n));
                if (candidate.stream().anyMatch(String::isEmpty)) continue;
                int widest = candidate.stream().mapToInt(fontWidth).max().orElse(0);
                if (widest < bestWidth) {
                    bestWidth = widest;
                    best = candidate;
                }
                if (count != 3) break;
            }
        }
        return best == null ? List.of(motd) : best;
    }

    /** Words split on plain spaces (a no-break space keeps French punctuation attached); words too long to wrap are cut. */
    static List<String> words(String motd) {
        List<String> out = new java.util.ArrayList<>();
        for (String word : motd.strip().split(" +")) {
            for (int i = 0; i < word.length(); i += MAX_WORD) out.add(word.substring(i, Math.min(word.length(), i + MAX_WORD)));
        }
        return out;
    }

    private static String join(List<String> words, int from, int to) {
        return String.join(" ", words.subList(from, to));
    }

    /** The largest splash that fits a {@code maxWidth} x {@code maxHeight} box once tilted, never above vanilla's size. */
    public static Layout layout(String motd, ToIntFunction<String> fontWidth, long millis, float maxWidth, float maxHeight) {
        Layout best = null;
        for (int count = 1; count <= MAX_LINES; count++) {
            List<String> lines = lines(motd, count, fontWidth);
            if (best != null && lines.size() <= best.lines().size()) break;
            int widest = Math.max(1, lines.stream().mapToInt(fontWidth).max().orElse(1));
            float height = GLYPH_HEIGHT + LINE_HEIGHT * (lines.size() - 1);
            float boxW = (float) (widest * COS + height * SIN), boxH = (float) (widest * SIN + height * COS);
            float vanilla = PULSE_MAX * 100f / (widest + 32) * DESIGN_GUI_SCALE;
            float scale = Math.min(Math.min(vanilla, (float) MAX_WIDTH / widest), Math.min(maxWidth / boxW, maxHeight / boxH));
            if (best == null || scale > best.scale()) best = new Layout(lines, scale, boxW * scale, boxH * scale);
            // Fewer lines read more like vanilla's splash: wrap only while the text is still too small.
            if (best.scale() * GLYPH_HEIGHT >= COMFORTABLE_GLYPH) break;
        }
        float pulse = pulse(millis) / PULSE_MAX;
        return new Layout(best.lines(), best.scale() * pulse, best.width(), best.height());
    }
}
