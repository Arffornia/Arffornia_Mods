package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.FontMetrics;
import fr.thegostsniperfr.arffornia.client.screen.title.TitleFonts;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The look of the tutorial screens and HUD, shared with the title screen (spec 007) and the Achievements screen
 * (spec 024): plum panels, an orange rim and the title screen's TTF families, picked per physical size like
 * {@link TitleFonts}. Sizes are in GUI pixels.
 */
public final class TutorialPaint {
    public static final int INK = ArfTokens.TEXT;
    public static final int SOFT = ArfTokens.PLUM_200;
    public static final int MUTED = ArfTokens.TEXT_MUTED;
    public static final int FAINT = ArfTokens.TEXT_MUTED;
    public static final int HOT = ArfTokens.ACCENT;
    public static final int ORANGE = ArfTokens.ACCENT;
    public static final int PEACH = ArfTokens.ACCENT_TEXT;
    public static final int GREEN = ArfTokens.STATE_SUCCESS;
    public static final int RIM = ArfTokens.BORDER;
    public static final int CARD = ArfTokens.SURFACE_RAISED;
    public static final int CARD_DIM = ArfTokens.PLUM_900;
    public static final int PANEL_TOP = 0xF0000000 | (ArfTokens.SURFACE & 0xFFFFFF);
    public static final int PANEL_BOTTOM = 0xF0000000 | (ArfTokens.PLUM_900 & 0xFFFFFF);

    public enum Align { LEFT, CENTER, RIGHT }

    private TutorialPaint() {
    }

    static Font font() {
        return Minecraft.getInstance().font;
    }

    /**
     * Minecraft puts a glyph's top {@code 7 - bearing} em units below the drawing origin (SheetGlyphInfo#getTop); the
     * origin is snapped so that point lands on a physical pixel edge, which puts every glyph row on one pixel row.
     */
    private static final float GLYPH_ORIGIN = 7f;

    private static int pixelsPerEm(float size) {
        return TitleFonts.pixelTier(size * (float) FitScale.pixelScale());
    }

    /**
     * GUI pixels per em unit for text of {@code size}: the size is rounded to a whole raster size in physical pixels so
     * each texel of a glyph covers exactly one pixel. Glyph textures are sampled without filtering, so any other ratio
     * drops or doubles texel columns and rows.
     */
    private static float emScale(float size) {
        return pixelsPerEm(size) / (float) FitScale.pixelScale() / TitleFonts.EM;
    }

    private static ResourceLocation fontFor(String family, float size) {
        return TitleFonts.pixelFont(family, pixelsPerEm(size));
    }

    private static float originY(float y, float scale) {
        return snap(y + GLYPH_ORIGIN * scale) - GLYPH_ORIGIN * scale;
    }

    private static FormattedText styled(Component text, String family, float size) {
        ResourceLocation id = fontFor(ArfKit.family(text.getString(), family, size), size);
        return Component.empty().append(text).withStyle(s -> s.withFont(id));
    }

    /** Width in GUI pixels; measured with the splitter, never {@code Font.width} (rounded, and replaced by Emojiful). */
    public static float width(Component text, String family, float size) {
        return font().getSplitter().stringWidth(styled(text, family, size)) * emScale(size);
    }

    /**
     * Draws {@code text} with the top of its em box at {@code top}, its capitals centred in that box
     * ({@link FontMetrics#ORIGIN_DROP}); unstyled parts take {@code argb}. Returns its width.
     */
    public static float text(GuiGraphics g, Component text, String family, float size, float x, float top, int argb, Align align) {
        FormattedText line = styled(text, family, size);
        float scale = emScale(size);
        float width = font().getSplitter().stringWidth(line) * scale;
        float left = switch (align) {
            case LEFT -> x;
            case CENTER -> x - width / 2;
            case RIGHT -> x - width;
        };
        keys(g, line, scale, size, snap(left), top);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(snap(left), originY(top + FontMetrics.ORIGIN_DROP * scale, scale), 0);
        pose.scale(scale, scale, 1);
        g.drawString(font(), Language.getInstance().getVisualOrder(line), 0, 0, argb, false);
        pose.popPose();
        return width;
    }

    /** The caps under the keys {@link KeyText} named in {@code line}, and its mice. */
    private static void keys(GuiGraphics g, FormattedText line, float scale, float size, float left, float top) {
        float[] x = {left};
        line.visit((style, part) -> {
            float w = font().getSplitter().stringWidth(FormattedText.of(part, style)) * scale;
            if (KeyText.CAP.equals(style.getInsertion())) {
                cap(g, x[0], top, w, size);
            } else if (KeyText.MOUSE_LEFT.equals(style.getInsertion()) || KeyText.MOUSE_RIGHT.equals(style.getInsertion())) {
                mouse(g, x[0] + w / 2, top, size, KeyText.MOUSE_LEFT.equals(style.getInsertion()));
            }
            x[0] += w;
            return Optional.empty();
        }, Style.EMPTY);
    }

    private static void cap(GuiGraphics g, float x, float top, float w, float size) {
        ArfKit.chamfer(g, x, top - 1, w, size + 2, 1.5f, 1.5f, 1.5f, 1.5f, BrandPaint.LINE);
        ArfKit.chamfer(g, x + 0.5f, top - 0.5f, w - 1, size + 0.5f, 1, 1, 1, 1, BrandPaint.KEY);
    }

    private static void mouse(GuiGraphics g, float cx, float top, float size, boolean isLeft) {
        float w = size * 0.72f, h = size, x = snap(cx - w / 2), button = h * 0.45f, line = 0.5f;
        ArfKit.chamfer(g, x, top, w, h, 2, 2, 2, 2, INK);
        ArfKit.chamfer(g, x + line, top + line, w - 2 * line, h - 2 * line, 1.5f, 1.5f, 1.5f, 1.5f, BrandPaint.KEY);
        ArfKit.chamfer(g, isLeft ? x + line : x + w / 2, top + line, w / 2 - line, button - line, isLeft ? 1.5f : 0, isLeft ? 0 : 1.5f, 0, 0, ORANGE);
        ArfKit.chamfer(g, x + w / 2 - line / 2, top, line, button, 0, 0, 0, 0, INK);
        ArfKit.chamfer(g, x, top + button, w, line, 0, 0, 0, 0, INK);
    }

    /** {@code v} on the physical pixel grid: glyphs are sampled without filtering, so a fractional origin smears them. */
    static float snap(float v) {
        double scale = FitScale.pixelScale();
        return (float) (Math.round(v * scale) / scale);
    }

    /** Word-wrapped lines of at most {@code maxWidth} GUI pixels, at most {@code maxLines}. */
    public static List<FormattedText> wrap(Component text, String family, float size, float maxWidth, int maxLines) {
        float scale = emScale(size);
        List<FormattedText> lines = new ArrayList<>(font().getSplitter().splitLines(styled(text, family, size), (int) (maxWidth / scale), Style.EMPTY));
        GuiLint.wrapped(text.getString(), lines);
        return lines.size() > maxLines ? lines.subList(0, maxLines) : lines;
    }

    /** Draws wrapped lines from {@link #wrap}; returns the height used. */
    public static float lines(GuiGraphics g, List<FormattedText> lines, float size, float lineHeight, float x, float top, int argb, Align align) {
        float scale = emScale(size);
        float y = top;
        for (FormattedText line : lines) {
            float width = font().getSplitter().stringWidth(line) * scale;
            float left = align == Align.CENTER ? x - width / 2 : align == Align.RIGHT ? x - width : x;
            keys(g, line, scale, size, snap(left), y);
            var pose = g.pose();
            pose.pushPose();
            pose.translate(snap(left), originY(y + FontMetrics.ORIGIN_DROP * scale, scale), 0);
            pose.scale(scale, scale, 1);
            FormattedCharSequence sequence = Language.getInstance().getVisualOrder(line);
            g.drawString(font(), sequence, 0, 0, argb, false);
            pose.popPose();
            y += lineHeight;
        }
        return y - top;
    }

    /** The Achievements screen's panel: a plum gradient in a thin orange edge. */
    public static void panel(GuiGraphics g, int left, int top, int right, int bottom) {
        g.fill(left - 1, top - 1, right + 1, bottom + 1, BrandPaint.EDGE);
        g.fillGradient(left, top, right, bottom, PANEL_TOP, PANEL_BOTTOM);
    }

    /** A key cap such as {@code [Ctrl + U]}: dark plate, light rim, the key in the label family. Returns its width. */
    public static float keyCap(GuiGraphics g, Component key, float size, float x, float top, Align align) {
        float textW = width(key, "label", size);
        float w = textW + size * 0.9f;
        float h = size * 1.45f;
        float left = align == Align.CENTER ? x - w / 2 : align == Align.RIGHT ? x - w : x;
        float plateTop = top - h * 0.18f;
        TitlePainter.roundedBar(g, left, plateTop, w, h, ArfTokens.PLUM_500);
        TitlePainter.roundedBar(g, left + 0.75f, plateTop + 0.75f, w - 1.5f, h - 1.5f, ArfTokens.PLUM_900);
        text(g, key, "label", size, left + w / 2, plateTop + (h - size) / 2, PEACH, Align.CENTER);
        return w;
    }

    /** An item drawn at {@code size} GUI pixels, centred on (cx, cy). */
    public static void item(GuiGraphics g, ItemStack stack, float cx, float cy, float size) {
        if (stack.isEmpty()) {
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx - size / 2, cy - size / 2, 0);
        pose.scale(size / 16f, size / 16f, 1);
        g.renderItem(stack, 0, 0);
        pose.popPose();
    }

    /** The title screen's hex plate behind an icon: a dark base, a plum face and, when lit, an orange rim. */
    public static void hexPlate(GuiGraphics g, float cx, float cy, float w, boolean lit, float glow) {
        float h = w * 0.866f;
        if (glow > 0) {
            TitlePainter.disc(g, cx, cy, w * 0.85f, TitlePainter.alpha(0.35f * glow, ArfTokens.ACCENT), TitlePainter.alpha(0, ArfTokens.ACCENT));
        }
        TitlePainter.hex(g, cx, cy + w * 0.05f, w, h, ArfTokens.PLUM_900, ArfTokens.PLUM_950);
        if (lit) {
            TitlePainter.hex(g, cx, cy, w, h, 0xFFFFB36B, ArfTokens.BRAND_ORANGE_DEEP);
        } else {
            TitlePainter.hex(g, cx, cy, w, h, TitlePainter.alpha(0.62f, 0xd6c4ec), TitlePainter.alpha(0.85f, 0x0a0410));
        }
        TitlePainter.hex(g, cx, cy, w - 3.5f, h - 3f, ArfTokens.PLUM_800, ArfTokens.PLUM_900);
    }

    public static float clamp01(float v) {
        return Math.max(0, Math.min(1, v));
    }

    public static float easeOut(float x) {
        return 1 - (float) Math.pow(1 - clamp01(x), 3);
    }
}
