package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Small pixel icons drawn from text rows, one character per GUI pixel, so they stay sharp at every GUI scale. A letter is
 * a colour of the kit, a dot is empty.
 */
public enum ArfIcons {
    CLOCK(
            "..mmmm..",
            ".m....m.",
            "m...w..m",
            "m...w..m",
            "m...ww.m",
            "m......m",
            ".m....m.",
            "..mmmm.."),
    FLAME(
            "...o....",
            "...oo...",
            "..ooo.o.",
            ".oogoo.o",
            ".ogggoo.",
            "oogwggo.",
            "oggwwgo.",
            ".oggggo.",
            "..oooo.."),
    FLAME_OUT(
            "...b....",
            "...bb...",
            "..bbb.b.",
            ".bbdbb.b",
            ".bdddbb.",
            "bbdddbb.",
            "bdddddb.",
            ".bddddb.",
            "..bbbb.."),
    ARROW(
            "o...",
            "oo..",
            "ooo.",
            "oooo",
            "ooo.",
            "oo..",
            "o..."),
    WARN(
            "....r....",
            "...rrr...",
            "...rwr...",
            "..rrwrr..",
            "..rrwrr..",
            ".rrrrrrr.",
            ".rrrwrrr.",
            "rrrrrrrrr"),
    LIST(
            "ww.wwwwww",
            ".........",
            "ww.wwwww.",
            ".........",
            "ww.wwwwww",
            ".........",
            "ww.wwww..");

    private final String[] rows;

    ArfIcons(String... rows) {
        this.rows = rows;
    }

    public int width() {
        return rows[0].length();
    }

    public int height() {
        return rows.length;
    }

    /** Draws the icon with its top-left at ({@code x}, {@code y}); every colour is multiplied by {@code alpha} (0..1). */
    public void draw(GuiGraphics g, int x, int y, float alpha) {
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            int start = 0;
            while (start < line.length()) {
                char c = line.charAt(start);
                int end = start + 1;
                while (end < line.length() && line.charAt(end) == c) {
                    end++;
                }
                if (c != '.') {
                    g.fill(x + start, y + row, x + end, y + row + 1, fade(colour(c), alpha));
                }
                start = end;
            }
        }
    }

    private static int colour(char c) {
        return switch (c) {
            case 'w' -> ArfTokens.TEXT;
            case 'm' -> ArfTokens.TEXT_MUTED;
            case 'd' -> ArfTokens.PLUM_700;
            case 'b' -> ArfTokens.PLUM_500;
            case 'o' -> ArfTokens.ACCENT;
            case 'g' -> ArfKit.GOLD;
            case 'r' -> ArfTokens.STATE_DANGER;
            default -> 0;
        };
    }

    private static int fade(int argb, float alpha) {
        return Math.round((argb >>> 24) * Math.max(0, Math.min(1, alpha))) << 24 | argb & 0xFFFFFF;
    }
}
