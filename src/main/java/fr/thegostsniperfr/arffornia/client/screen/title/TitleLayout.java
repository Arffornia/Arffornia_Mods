package fr.thegostsniperfr.arffornia.client.screen.title;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Where everything of the title screen sits for a window of {@code w} x {@code h} physical pixels. Lengths are in design
 * pixels ({@link #k} physical pixels each, a 1920x1080 window has 1), so the GUI scale plays no part. The title holds to
 * the left edge and the menu to the right edge: a wide window shows more of the place behind, never black bars.
 */
record TitleLayout(float k, float width, float height, boolean small, int texel, float unit, float menuX, float menuY) {
    /** Plate sizes in plate pixels: every tile and its visible thickness. */
    static final int PLATE_W = 74, PLATE_H = 64, DEPTH = 4;
    static final float MARGIN = 96;
    /**
     * The left column's scale against the design; what it needs beside the menu for the longest yellow line; and the middle
     * of its brand and texts under the small line that opens it. The last two in the column's own lengths.
     */
    private static final float COLUMN_SCALE = 0.92f, COLUMN_WIDTH = 900, COLUMN_MIDDLE = 156, COLUMN_GAP = 16;
    private static final int SMALL_WINDOW = 600;
    private static final Object[][] RINGED = {
            { "single", 0, -72 }, { "mile", 62, -36 }, { "mods", 62, 36 }, { "options", 0, 72 }, { "quit", -62, 36 }, { "news", -62, -36 } };

    record Tile(String id, float x, float y, float w, float h) {
        boolean contains(double px, double py) {
            double dx = Math.abs(px - x), dy = Math.abs(py - y);
            return dy <= h / 2 && dx <= w / 2 - dy / 2;
        }

        boolean play() {
            return id.equals("play");
        }
    }

    static TitleLayout of(int w, int h) {
        float k = Math.min(w / 1920f, h / 1080f);
        boolean small = h < SMALL_WINDOW;
        // Every plate pixel covers a whole number of screen pixels, so the plates stay sharp in any window.
        int texel = Math.max(1, Math.round(4 * k));
        float unit = texel / k, width = w / k, height = h / k;
        float x = width - 115 * unit - Math.min(260, (width - 1920) * 0.2f), y = height / 2 - (small ? 0 : 5 * unit);
        return new TitleLayout(k, width, height, small, texel, unit, Math.round(x * k) / k, Math.round(y * k) / k);
    }

    /** The least physical pixels an em of a text whose size in a small window would be unreadable; no floor in others. */
    float atLeast(float physicalPixels) {
        return small ? physicalPixels : 0;
    }

    /** The left corner of the leftmost tiles. */
    float menuLeft() {
        return tiles().stream().map(t -> t.x() - t.w() / 2).min(Float::compare).orElseThrow();
    }

    float columnScale() {
        return Math.min(COLUMN_SCALE, (menuLeft() - MARGIN - COLUMN_GAP) / COLUMN_WIDTH);
    }

    /** The height of the small line over the wordmark. Like the launcher's home, the column is centred on the height of the main button. */
    float columnTop() {
        return menuY - COLUMN_MIDDLE * columnScale();
    }

    List<Tile> tiles() {
        List<Tile> tiles = new ArrayList<>();
        tiles.add(new Tile("play", menuX, menuY, PLATE_W * unit, PLATE_H * unit));
        for (Object[] t : RINGED) {
            tiles.add(new Tile((String) t[0], menuX + (int) t[1] * unit, menuY + (int) t[2] * unit, PLATE_W * unit, PLATE_H * unit));
        }
        return tiles;
    }

    Optional<Tile> tileAt(double x, double y) {
        return tiles().stream().filter(t -> t.contains(x, y)).findFirst();
    }

    /** The scene switch: previous, name, next, slideshow ({@code slideWidth} 0 leaves the slideshow out). */
    Bar bar(float nameWidth, float slideWidth) {
        float h = small ? 56 : 46;
        return new Bar(MARGIN, height - (small ? 128 : 120), h, nameWidth, slideWidth);
    }

    record Bar(float x, float y, float h, float nameWidth, float slideWidth) {
        float width() {
            return 2 * h + nameWidth + slideWidth;
        }

        float left(String id) {
            return switch (id) {
                case "prev" -> x;
                case "next" -> x + h + nameWidth;
                default -> x + 2 * h + nameWidth;
            };
        }

        float width(String id) {
            return id.equals("auto") ? slideWidth : h;
        }

        Optional<String> at(double px, double py) {
            if (py < y || py > y + h) return Optional.empty();
            return TitleNavigation.SWITCH.stream().filter(id -> px >= left(id) && px < left(id) + width(id)).findFirst();
        }
    }
}
