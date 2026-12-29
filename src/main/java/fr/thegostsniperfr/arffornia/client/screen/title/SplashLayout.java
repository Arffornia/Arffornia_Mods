package fr.thegostsniperfr.arffornia.client.screen.title;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * The yellow line over the title's last letter, tilted clockwise like the launcher's: how it is cut into lines and at which size. A long
 * message of the day wraps, then shrinks, so that it touches neither the title nor the menu. Design pixels.
 */
record SplashLayout(List<String> lines, float size, float textWidth) {
    static final float ANGLE_DEGREES = 16, SIZE = 31, MIN_SIZE = 20, LINE_HEIGHT = 1.13f, PULSE = 0.045f;
    static final float MAX_WIDTH = 290;
    static final int MAX_LINES = 4;
    static final int MAX_WORD = 23;
    /** Between the title's letters and the middle of the line's lower edge. */
    static final float GAP = 8;
    private static final double COS = Math.cos(Math.toRadians(ANGLE_DEGREES)), SIN = Math.sin(Math.toRadians(ANGLE_DEGREES));

    /** {@code widthAtSize1}: a line's width divided by its font size. */
    static SplashLayout of(String text, ToDoubleFunction<String> widthAtSize1) {
        List<String> words = words(text);
        float size = SIZE;
        List<String> lines = wrap(words, widthAtSize1, MAX_WIDTH / size);
        while ((lines.size() > MAX_LINES || widest(lines, widthAtSize1) * size > MAX_WIDTH) && size > MIN_SIZE) {
            size--;
            lines = wrap(words, widthAtSize1, MAX_WIDTH / size);
        }
        return new SplashLayout(lines, size, (float) widest(lines, widthAtSize1) * size);
    }

    private static double widest(List<String> lines, ToDoubleFunction<String> width) {
        return lines.stream().mapToDouble(width).max().orElse(0);
    }

    float textHeight() {
        return lines.size() * size * LINE_HEIGHT;
    }

    /**
     * The centre of the tilted text in the {@link TitleScenery#column}. The middle of its lower edge stands over the end of
     * the last A; where the small line over the title, {@code eyebrow} wide, is held at a readable size in a tiny window and
     * runs under the text, it stands over that line instead.
     */
    float[] centre(TitleLayout layout, int[] word, float eyebrow) {
        float x = TitleLayout.MARGIN - 3 + TitleScenery.wordWidth(word) - 10, y = layout.columnTop() + TitleScenery.WORD_DOWN - GAP;
        float beyond = TitleLayout.MARGIN + TitleScenery.EYEBROW_RIGHT + eyebrow + GAP - x;
        if (beyond > -textWidth / 2 * COS) y = Math.min(y, layout.columnTop() - 1.5f * TitleScenery.EYEBROW - GAP - (float) (beyond * SIN / COS));
        return new float[] { x + (float) (textHeight() / 2 * SIN), y - (float) (textHeight() / 2 * COS) };
    }

    /** Half the width of the box around the tilted text at the top of its pulse. */
    float halfWidth() {
        return (float) (textWidth / 2 * COS + textHeight() / 2 * SIN) * (1 + PULSE);
    }

    /** Half the height of that box. */
    float halfHeight() {
        return (float) (textWidth / 2 * SIN + textHeight() / 2 * COS) * (1 + PULSE);
    }

    static float pulse(float seconds) {
        return 1 + PULSE * (0.5f + 0.5f * (float) Math.sin(seconds * 3.2));
    }

    /** Words split on plain spaces (a no-break space keeps French punctuation attached); words too long to wrap are cut. */
    static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        for (String word : text.strip().split(" +")) {
            for (int i = 0; i < word.length(); i += MAX_WORD) out.add(word.substring(i, Math.min(word.length(), i + MAX_WORD)));
        }
        return out;
    }

    private static List<String> wrap(List<String> words, ToDoubleFunction<String> width, double room) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : words) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && width.applyAsDouble(longer) > room) {
                lines.add(line);
                line = word;
            } else {
                line = longer;
            }
        }
        if (!line.isEmpty()) lines.add(line);
        return lines.size() == 2 ? evenPair(words, width) : lines;
    }

    private static List<String> evenPair(List<String> words, ToDoubleFunction<String> width) {
        List<String> best = List.of();
        double narrowest = Double.MAX_VALUE;
        for (int i = 1; i < words.size(); i++) {
            List<String> pair = List.of(String.join(" ", words.subList(0, i)), String.join(" ", words.subList(i, words.size())));
            double widest = widest(pair, width);
            if (widest < narrowest) {
                narrowest = widest;
                best = pair;
            }
        }
        return best;
    }
}
