package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Game screens in Minecraft's own look (decision 2026-12-16, direction C "Schéma vanilla"): the grey bevelled panel,
 * vanilla slots, the bitmap font and the furnace's flame and arrow, all taken from vanilla textures so resource packs
 * restyle them too. Process diagrams draw with block textures at one texel per GUI pixel. The site's colours
 * ({@link ArfTokens}) stay in menus, the launcher and the website.
 */
public final class VanillaGui {
    public static final int LABEL = 0xFF404040;
    /** Step colours; each keeps 4.5:1 against the panel grey. */
    public static final int STEP_ACTIVE = 0xFF1A1A1A;
    public static final int STEP_DONE = 0xFF145A14;
    public static final int STEP_IDLE = 0xFF505050;
    public static final int RED = 0xFFA00000;
    public static final int MARK = 0xFFE01B1B;
    public static final int NOTE_FILL = 0xFFFFF4D6;
    public static final int PANEL = 0xFFC6C6C6;
    public static final int SLOT_FILL = 0xFF8B8B8B;
    public static final int SLOT_DARK = 0xFF373737;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int PIPE = 0xFF8B8B8B;
    public static final int PIPE_EDGE = 0xFF555555;

    private static final ResourceLocation PANEL_TEXTURE = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");
    private static final int PANEL_TEXTURE_W = 248;
    private static final int PANEL_TEXTURE_H = 166;
    private static final int BORDER = 4;
    private static final ResourceLocation FURNACE = ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");
    private static final ResourceLocation SLOT = ResourceLocation.withDefaultNamespace("container/slot");
    private static final ResourceLocation LIT = ResourceLocation.withDefaultNamespace("container/furnace/lit_progress");
    private static final ResourceLocation BURN = ResourceLocation.withDefaultNamespace("container/furnace/burn_progress");
    public static final int ARROW_W = 24;
    public static final int ARROW_H = 16;
    public static final int FLAME = 14;

    private VanillaGui() {
    }

    public static ResourceLocation block(String name) {
        return ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png");
    }

    /** The vanilla container panel at any size: the demo screen's panel cut in nine, its flat middle filled. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        int innerW = w - 2 * BORDER;
        int innerH = h - 2 * BORDER;
        int srcW = PANEL_TEXTURE_W - 2 * BORDER;
        int srcH = PANEL_TEXTURE_H - 2 * BORDER;
        g.blit(PANEL_TEXTURE, x, y, 0, 0, BORDER, BORDER, 256, 256);
        g.blit(PANEL_TEXTURE, x + w - BORDER, y, PANEL_TEXTURE_W - BORDER, 0, BORDER, BORDER, 256, 256);
        g.blit(PANEL_TEXTURE, x, y + h - BORDER, 0, PANEL_TEXTURE_H - BORDER, BORDER, BORDER, 256, 256);
        g.blit(PANEL_TEXTURE, x + w - BORDER, y + h - BORDER, PANEL_TEXTURE_W - BORDER, PANEL_TEXTURE_H - BORDER, BORDER, BORDER, 256, 256);
        for (int dx = 0; dx < innerW; dx += srcW) {
            int cw = Math.min(srcW, innerW - dx);
            g.blit(PANEL_TEXTURE, x + BORDER + dx, y, BORDER, 0, cw, BORDER, 256, 256);
            g.blit(PANEL_TEXTURE, x + BORDER + dx, y + h - BORDER, BORDER, PANEL_TEXTURE_H - BORDER, cw, BORDER, 256, 256);
        }
        for (int dy = 0; dy < innerH; dy += srcH) {
            int ch = Math.min(srcH, innerH - dy);
            g.blit(PANEL_TEXTURE, x, y + BORDER + dy, 0, BORDER, BORDER, ch, 256, 256);
            g.blit(PANEL_TEXTURE, x + w - BORDER, y + BORDER + dy, PANEL_TEXTURE_W - BORDER, BORDER, BORDER, ch, 256, 256);
        }
        g.fill(x + BORDER, y + BORDER, x + w - BORDER, y + h - BORDER, PANEL);
        GuiLint.box(g, "panel", x, y, w, h, 0xFF000000, PANEL, "", false);
    }

    /** A vanilla slot frame around the item at ({@code itemX}, {@code itemY}). */
    public static void slot(GuiGraphics g, int itemX, int itemY) {
        g.blitSprite(SLOT, itemX - 1, itemY - 1, 18, 18);
    }

    /** A sunken box like a slot: dark top-left edge, white bottom-right edge. */
    public static void inset(GuiGraphics g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, SLOT_DARK);
        g.fill(x + 1, y + 1, x + w, y + h, WHITE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    /**
     * The furnace arrow, filled left to right. Vanilla's white fill is near the panel grey and read as empty, so the
     * empty arrow is darkened and the fill drawn green: the progress shows at a glance.
     */
    public static void arrow(GuiGraphics g, int x, int y, float fraction) {
        g.setColor(0.62F, 0.62F, 0.62F, 1F);
        g.blit(FURNACE, x, y, 79, 34, ARROW_W, ARROW_H, 256, 256);
        int filled = Math.round(ARROW_W * clamp(fraction));
        if (filled > 0) {
            g.setColor(0.33F, 0.8F, 0.27F, 1F);
            g.blitSprite(BURN, ARROW_W, ARROW_H, 0, 0, x, y, filled, ARROW_H);
        }
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** The furnace flame meter, lit from the bottom up. */
    public static void flame(GuiGraphics g, int x, int y, float fraction) {
        g.blit(FURNACE, x, y, 56, 36, FLAME, FLAME, 256, 256);
        int lit = (int) Math.ceil(FLAME * clamp(fraction));
        if (lit > 0) {
            g.blitSprite(LIT, FLAME, FLAME, 0, FLAME - lit, x, y + FLAME - lit, FLAME, lit);
        }
    }

    /**
     * Fills a box with a block texture at one texel per GUI pixel, its pattern anchored at ({@code ox}, {@code oy}) so
     * neighbouring pieces line up. {@code frame} picks the frame of an animated strip {@code frames} tiles high.
     */
    public static void tile(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int ox, int oy, int frame, int frames) {
        int textureH = 16 * frames;
        int frameV = 16 * Math.floorMod(frame, frames);
        int row = y;
        while (row < y + h) {
            int v = Math.floorMod(row - oy, 16);
            int ch = Math.min(16 - v, y + h - row);
            int col = x;
            while (col < x + w) {
                int u = Math.floorMod(col - ox, 16);
                int cw = Math.min(16 - u, x + w - col);
                g.blit(texture, col, row, u, frameV + v, cw, ch, 16, textureH);
                col += cw;
            }
            row += ch;
        }
    }

    public static void tile(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h) {
        tile(g, texture, x, y, w, h, x, y, 0, 1);
    }

    /** The frame of an animated block texture at game time {@code ticks}, at its vanilla speed of one frame per {@code ticksPerFrame}. */
    public static int frame(float ticks, int ticksPerFrame) {
        return (int) (ticks / ticksPerFrame);
    }

    /** A grey pipe like the brewing stand's, along an axis-aligned path of points, {@code width} px wide. */
    public static void pipe(GuiGraphics g, int width, int... points) {
        for (int pass = 0; pass < 2; pass++) {
            int grow = pass == 0 ? 1 : 0;
            int colour = pass == 0 ? PIPE_EDGE : PIPE;
            for (int i = 0; i + 3 < points.length; i += 2) {
                int x0 = Math.min(points[i], points[i + 2]);
                int x1 = Math.max(points[i], points[i + 2]);
                int y0 = Math.min(points[i + 1], points[i + 3]);
                int y1 = Math.max(points[i + 1], points[i + 3]);
                int half = width / 2;
                g.fill(x0 - half - grow, y0 - half - grow, x1 - half + width + grow, y1 - half + width + grow, colour);
            }
        }
    }

    /** A red frame around a stuck part of a diagram; colour is never alone, a badge and words go with it. */
    public static void blocked(GuiGraphics g, int x, int y, int w, int h) {
        g.renderOutline(x - 1, y - 1, w + 2, h + 2, MARK);
        g.renderOutline(x - 2, y - 2, w + 4, h + 4, RED);
    }

    /** A 9x9 red badge with a white exclamation mark. */
    public static void badge(GuiGraphics g, Font font, int x, int y) {
        g.fill(x, y, x + 9, y + 9, RED);
        g.renderOutline(x, y, 9, 9, 0xFF5A0000);
        GuiLint.box(g, "badge", x, y, 9, 9, WHITE, RED, "", false);
        g.drawString(font, "!", x + 4 - font.width("!") / 2 + 1, y + 1, WHITE, false);
    }

    /** The width {@link #note} needs for {@code lines}. */
    public static int noteWidth(Font font, List<Component> lines) {
        int w = 0;
        for (Component line : lines) {
            w = Math.max(w, font.width(line));
        }
        return w + 6;
    }

    public static int noteHeight(List<Component> lines) {
        return lines.size() * 10 + 3;
    }

    /** A short reason by a stuck step: cream card, red edge, the reason in red, what to do under it. */
    public static void note(GuiGraphics g, Font font, List<Component> lines, int x, int y) {
        int w = noteWidth(font, lines);
        int h = noteHeight(lines);
        g.fill(x, y, x + w, y + h, NOTE_FILL);
        g.renderOutline(x, y, w, h, RED);
        GuiLint.box(g, "card", x, y, w, h, RED, NOTE_FILL, "", false);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x + 3, y + 2 + i * 10, i == 0 ? RED : LABEL, false);
        }
    }

    /** A label; returns its width. */
    public static int label(GuiGraphics g, Font font, Component text, int x, int y, int colour) {
        g.drawString(font, text, x, y, colour, false);
        return font.width(text);
    }

    public static void underline(GuiGraphics g, int x, int y, int w, int colour) {
        g.fill(x, y + 9, x + w, y + 10, colour);
    }

    /** Splits {@code text} into lines no wider than {@code width}. */
    public static List<FormattedCharSequence> wrap(Font font, Component text, int width) {
        return font.split(text, width);
    }

    public static float clamp(float fraction) {
        return Math.max(0, Math.min(1, fraction));
    }
}
