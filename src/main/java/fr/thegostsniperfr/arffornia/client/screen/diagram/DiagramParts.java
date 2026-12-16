package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Pieces of the machine diagrams, drawn from vanilla block textures at one texel per GUI pixel and flat pixel colours:
 * no glow, no blur, so they sit in the vanilla panel like the brewing stand's bubbles and pipes.
 */
public final class DiagramParts {
    static final ResourceLocation BRICKS = VanillaGui.block("bricks");
    static final ResourceLocation COBBLE = VanillaGui.block("cobblestone");
    static final ResourceLocation SMOOTH_STONE = VanillaGui.block("smooth_stone");
    static final ResourceLocation STONE_BRICKS = VanillaGui.block("stone_bricks");
    static final ResourceLocation IRON = VanillaGui.block("iron_block");
    static final ResourceLocation ANVIL = VanillaGui.block("anvil");
    static final ResourceLocation RAIL = VanillaGui.block("rail");
    static final ResourceLocation LAVA = VanillaGui.block("lava_still");
    static final ResourceLocation REDSTONE = VanillaGui.block("redstone_block");
    static final int LAVA_FRAMES = 20;

    static final int CAVITY = 0xFF261E1C;
    static final int SOOT = 0xFF281410;
    static final int MOLTEN = 0xFFFF8C14;
    static final int MOLTEN_DARK = 0xFFD6540A;
    static final int MOLTEN_LIGHT = 0xFFFFD65A;
    static final int IRON_DARK = 0xFF3C3C40;
    static final int IRON_MID = 0xFF78787E;
    static final int IRON_LIGHT = 0xFFAAAAB0;
    static final int CLAY = 0xFF965C40;
    static final int CLAY_DARK = 0xFF623828;
    static final int INGOT = 0xFFC8C8CE;
    static final int INGOT_LIGHT = 0xFFEBEBF0;
    static final int ASH = 0xFF787878;
    static final int GEAR = 0xFFAA9664;
    static final int GEAR_DARK = 0xFF5A4A2C;

    private DiagramParts() {
    }

    /** Half-width of a half ellipse {@code w} wide and {@code h} high at row {@code row} from its top. */
    private static int domeHalf(int w, int h, int row) {
        double dy = (h - row - 0.5) / h;
        return (int) Math.round(w / 2.0 * Math.sqrt(Math.max(0, 1 - dy * dy)));
    }

    /**
     * A brick dome in section over a cobblestone firebox: the walls {@code wall} px thick, a dark chamber inside.
     * Returns nothing; the chamber floor is at {@code y + h}, the firebox opening under it.
     */
    static void dome(GuiGraphics g, int x, int y, int w, int h, int wall) {
        int cx = x + w / 2;
        for (int row = 0; row < h; row++) {
            int outer = domeHalf(w, h, row);
            int inner = row >= wall ? domeHalf(w - 2 * wall, h - wall, row - wall) : 0;
            if (outer <= 0) {
                continue;
            }
            VanillaGui.tile(g, BRICKS, cx - outer, y + row, 2 * outer, 1, x, y, 0, 1);
            g.fill(cx - outer, y + row, cx - outer + 1, y + row + 1, SOOT);
            g.fill(cx + outer - 1, y + row, cx + outer, y + row + 1, SOOT);
            if (inner > 0) {
                g.fill(cx - inner, y + row, cx + inner, y + row + 1, CAVITY);
            }
        }
        int top = y + firstRow(w, h);
        int topHalf = domeHalf(w, h, firstRow(w, h));
        g.fill(cx - topHalf, top, cx + topHalf, top + 1, SOOT);
    }

    private static int firstRow(int w, int h) {
        for (int row = 0; row < h; row++) {
            if (domeHalf(w, h, row) > 0) {
                return row;
            }
        }
        return 0;
    }

    /** A cobblestone firebox with a dark opening; returns the opening's x, y, width, height. */
    static int[] firebox(GuiGraphics g, int x, int y, int w, int h) {
        VanillaGui.tile(g, COBBLE, x, y, w, h);
        g.renderOutline(x, y, w, h, 0xFF1E1E1E);
        int[] opening = {x + 4, y + 2, w - 8, h - 3};
        g.fill(opening[0], opening[1], opening[0] + opening[2], opening[1] + opening[3], 0xFF0C0806);
        g.fill(opening[0] + 1, opening[1] + 1, opening[0] + opening[2] - 1, opening[1] + opening[3], 0xFF181210);
        return opening;
    }

    /**
     * Coal on a grate under flame tongues, {@code lit} high in 0..1; dull red embers or grey ash when out. Drawn by hand:
     * a slice of vanilla's 16 px fire this short is only its striped base and reads as a bar, not a fire.
     */
    static void fireBed(GuiGraphics g, int x, int y, int w, int h, float lit, boolean embers, float ticks) {
        int bedY = y + h - 2;
        g.fill(x, bedY, x + w, bedY + 2, 0xFF282828);
        for (int i = 0; i < w; i += 3) {
            g.fill(x + i, bedY, x + i + 1, bedY + 1, lit > 0 ? 0xFFE0661A : embers ? 0xFF8C2A0E : ASH);
        }
        if (lit <= 0) {
            return;
        }
        int maxH = Math.round((h - 3) * (0.5F + 0.5F * lit));
        int step = (int) (ticks / 3);
        for (int c = 0; c < w; c++) {
            int tongue = (c + 1) / 4;
            int edge = Math.min((c + 1) % 4, 3 - (c + 1) % 4);
            int height = Math.round(maxH * (0.55F + 0.45F * noise(tongue * 7 + step))) - (edge == 0 ? 2 : 0);
            for (int d = 0; d < height; d++) {
                int colour = d == 0 ? 0xFFB83A0A : d <= 2 ? 0xFFE8701A : edge > 0 && d >= height / 2 ? 0xFFFFE27A : 0xFFFFA62E;
                g.fill(x + c, bedY - height + d, x + c + 1, bedY - height + d + 1, colour);
            }
        }
    }

    /** Electric heating elements in place of a fire: a zigzag coil glowing orange while it runs, dark when off. */
    static void heater(GuiGraphics g, int x, int y, int w, int h, boolean on, float ticks) {
        int top = y + 2;
        int bottom = y + h - 3;
        boolean bright = on && ((int) (ticks / 10) & 1) == 0;
        int core = on ? bright ? 0xFFFFB040 : 0xFFF08A28 : 0xFF4A3A36;
        int edge = on ? 0xFFB83A0A : 0xFF2A201E;
        for (int c = 0; c < w; c++) {
            int period = c % 8;
            int row = period < 4 ? top + (bottom - top) * period / 4 : top + (bottom - top) * (8 - period) / 4;
            g.fill(x + c, row - 1, x + c + 1, row + 2, edge);
        }
        for (int c = 0; c < w; c++) {
            int period = c % 8;
            int row = period < 4 ? top + (bottom - top) * period / 4 : top + (bottom - top) * (8 - period) / 4;
            g.fill(x + c, row, x + c + 1, row + 1, core);
        }
        g.fill(x, y + h - 2, x + w, y + h, 0xFF282828);
    }

    /** A steady pseudo-random 0..1 for flame heights: the same tongue keeps its height for a few frames. */
    private static float noise(int n) {
        int h = n * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA77;
        h ^= h >>> 13;
        return (h & 0xFF) / 255F;
    }

    /** Gears turning in place of a fire: the Create kinetic port in a firebox hatch. */
    static void gears(GuiGraphics g, int x, int y, int w, int h, float ticks) {
        int r = Math.min(5, h / 2 - 1);
        int cy = y + h / 2;
        int n = Math.max(1, (w - 2) / (2 * r + 4));
        for (int k = 0; k < n; k++) {
            int cx = x + 2 + r + k * (2 * r + 4);
            gear(g, cx, cy, r, ticks * 0.25F * (k % 2 == 0 ? 1 : -1));
        }
    }

    static void gear(GuiGraphics g, int cx, int cy, int r, float angle) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - dy * dy + 0.5));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, GEAR);
        }
        for (int k = 0; k < 6; k++) {
            double a = angle + k * Math.PI / 3;
            int tx = cx + (int) Math.round(Math.cos(a) * (r + 1));
            int ty = cy + (int) Math.round(Math.sin(a) * (r + 1));
            g.fill(tx - 1, ty - 1, tx + 1, ty + 1, GEAR_DARK);
        }
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, GEAR_DARK);
    }

    /** A clay crucible seen in section with molten metal up to {@code level} (0..1). */
    static void crucible(GuiGraphics g, int x, int y, int w, int h, float level, float ticks) {
        g.fill(x, y, x + w, y + h, CLAY_DARK);
        g.fill(x + 1, y, x + w - 1, y + h - 1, CLAY);
        g.fill(x + 2, y, x + w - 2, y + h - 2, 0xFF2C1E1A);
        int lh = Math.round((h - 2) * VanillaGui.clamp(level));
        if (lh > 0) {
            VanillaGui.tile(g, LAVA, x + 2, y + h - 2 - lh, w - 4, lh, x, y, VanillaGui.frame(ticks, 2), LAVA_FRAMES);
            g.fill(x + 2, y + h - 2 - lh, x + w - 2, y + h - 1 - lh, MOLTEN_LIGHT);
        }
    }

    /** A hopper-shaped funnel, 16 wide and 12 high. */
    static void hopper(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 6, 0xFF1E1E1E);
        g.fill(x, y, x + 16, y + 5, IRON_MID);
        g.fill(x + 2, y + 1, x + 14, y + 4, IRON_DARK);
        g.fill(x, y, x + 16, y + 1, IRON_LIGHT);
        for (int row = 0; row < 4; row++) {
            g.fill(x + 2 + row, y + 5 + row, x + 14 - row, y + 6 + row, row == 3 ? IRON_DARK : IRON_MID);
        }
        g.fill(x + 6, y + 9, x + 10, y + 12, IRON_DARK);
    }

    /** A brick chimney, smoking while {@code smoking}: flat grey puffs rising. */
    static void chimney(GuiGraphics g, int x, int y, int h, float ticks, boolean smoking) {
        VanillaGui.tile(g, BRICKS, x, y, 6, h);
        g.renderOutline(x, y, 6, h, SOOT);
        if (!smoking) {
            return;
        }
        int[] grey = {0xFF969696, 0xFF7D7D7D, 0xFF696969};
        for (int k = 0; k < 3; k++) {
            float phase = ((ticks / 40F) + k / 3F) % 1F;
            int py = (int) (y - 3 - phase * 6);
            int px = (int) (x + 2 + Mth.sin(phase * 6 + k) * 2 + phase * 4);
            int r = phase < 0.5F ? 1 : 2;
            g.fill(px - r, py - r, px + r, py + r, grey[Math.min(2, (int) (phase * 3))]);
        }
    }

    /** A stone ingot mould {@code w} wide and 6 high, filled to {@code fill} with molten metal, or set solid. */
    static void mould(GuiGraphics g, int x, int y, int w, float fill, boolean solid) {
        VanillaGui.tile(g, SMOOTH_STONE, x, y, w, 6);
        g.renderOutline(x, y, w, 6, 0xFF323232);
        g.fill(x + 3, y + 1, x + w - 3, y + 4, 0xFF464646);
        int fw = Math.round((w - 6) * VanillaGui.clamp(fill));
        if (fw > 0) {
            g.fill(x + 3, y + 1, x + 3 + fw, y + 4, solid ? INGOT : MOLTEN);
            g.fill(x + 3, y + 1, x + 3 + fw, y + 2, solid ? INGOT_LIGHT : MOLTEN_LIGHT);
        }
    }

    /** Molten metal running down a column with bright drops moving in it. */
    static void stream(GuiGraphics g, int x, int y0, int y1, float ticks) {
        if (y1 <= y0) {
            return;
        }
        g.fill(x, y0, x + 1, y1, MOLTEN);
        g.fill(x + 1, y0, x + 2, y1, MOLTEN_DARK);
        for (int k = 0; k < 2; k++) {
            int py = y0 + (int) (((ticks / 10F + k / 2F) % 1F) * (y1 - y0));
            g.fill(x, py, x + 1, py + 1, MOLTEN_LIGHT);
        }
    }

    /** A small 7x5 chunk of ore, for what moves inside a diagram. */
    static void ore(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 5, y + 1, 0xFFE8C8B0);
        g.fill(x, y + 1, x + 7, y + 4, 0xFFD8AF93);
        g.fill(x + 2, y + 2, x + 3, y + 3, 0xFFA67C5E);
        g.fill(x, y + 4, x + 7, y + 5, 0xFF82614A);
    }

    /** A small 9x4 ingot. */
    static void ingot(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 8, y + 1, INGOT_LIGHT);
        g.fill(x, y + 1, x + 9, y + 3, INGOT);
        g.fill(x, y + 3, x + 9, y + 4, 0xFF7C7C82);
    }

    /** A tray of smooth stone the finished pieces slide along. */
    static void tray(GuiGraphics g, int x, int y, int w) {
        VanillaGui.tile(g, SMOOTH_STONE, x, y, w, 3);
        g.fill(x, y + 3, x + w, y + 4, 0xFF2A2A2A);
    }

    /** "n. Name" in the step's colour, underlined while it runs; returns its width. Used by the Space Elevator's cost panel. */
    public static int step(GuiGraphics g, Font font, Component text, int x, int y, StepState state) {
        int colour = switch (state) {
            case ACTIVE -> VanillaGui.STEP_ACTIVE;
            case DONE -> VanillaGui.STEP_DONE;
            case BLOCKED -> VanillaGui.RED;
            case IDLE -> VanillaGui.STEP_IDLE;
        };
        int w = VanillaGui.label(g, font, text, x, y, colour);
        if (state == StepState.ACTIVE) {
            VanillaGui.underline(g, x, y, w - 1, colour);
        }
        return w;
    }
}
