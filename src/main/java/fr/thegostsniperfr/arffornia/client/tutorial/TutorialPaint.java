package fr.thegostsniperfr.arffornia.client.tutorial;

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

/**
 * The look of the tutorial screens and HUD, shared with the title screen (spec 007) and the Achievements screen
 * (spec 024): plum panels, an orange rim and the title screen's TTF families, picked per physical size like
 * {@link TitleFonts}. Sizes are in GUI pixels.
 */
public final class TutorialPaint {
    public static final int INK = 0xFFFFFFFF;
    public static final int SOFT = 0xFFD8CCD6;
    public static final int MUTED = 0xFFB9ADB6;
    public static final int FAINT = 0xFF8F7D8A;
    public static final int HOT = 0xFFFF7300;
    public static final int ORANGE = 0xFFFF8C2E;
    public static final int PEACH = 0xFFFFB36B;
    public static final int TEAL = 0xFF4FD1C5;
    public static final int GREEN = 0xFF42D392;
    public static final int RIM = 0xFF3A2C3E;
    public static final int CARD = 0xFF2E2233;
    public static final int CARD_DIM = 0xFF231A26;
    public static final int PANEL_TOP = 0xF0201722;
    public static final int PANEL_BOTTOM = 0xF0150F17;

    public enum Align { LEFT, CENTER, RIGHT }

    private TutorialPaint() {
    }

    static Font font() {
        return Minecraft.getInstance().font;
    }

    private static ResourceLocation fontFor(String family, float size) {
        return TitleFonts.font(family, size * (float) Minecraft.getInstance().getWindow().getGuiScale());
    }

    private static FormattedText styled(Component text, String family, float size) {
        ResourceLocation id = fontFor(family, size);
        return Component.empty().append(text).withStyle(s -> s.withFont(id));
    }

    /** Width in GUI pixels; measured with the splitter, never {@code Font.width} (rounded, and replaced by Emojiful). */
    public static float width(Component text, String family, float size) {
        return font().getSplitter().stringWidth(styled(text, family, size)) * size / TitleFonts.EM;
    }

    /** Draws {@code text} with the top of its em box at {@code top}; unstyled parts take {@code argb}. Returns its width. */
    public static float text(GuiGraphics g, Component text, String family, float size, float x, float top, int argb, Align align) {
        FormattedText line = styled(text, family, size);
        float scale = size / TitleFonts.EM;
        float width = font().getSplitter().stringWidth(line) * scale;
        float left = switch (align) {
            case LEFT -> x;
            case CENTER -> x - width / 2;
            case RIGHT -> x - width;
        };
        var pose = g.pose();
        pose.pushPose();
        pose.translate(left, top, 0);
        pose.scale(scale, scale, 1);
        g.drawString(font(), Language.getInstance().getVisualOrder(line), 0, 0, argb, false);
        pose.popPose();
        return width;
    }

    /** Word-wrapped lines of at most {@code maxWidth} GUI pixels, at most {@code maxLines}. */
    public static List<FormattedText> wrap(Component text, String family, float size, float maxWidth, int maxLines) {
        float scale = size / TitleFonts.EM;
        List<FormattedText> lines = new ArrayList<>(font().getSplitter().splitLines(styled(text, family, size), (int) (maxWidth / scale), Style.EMPTY));
        return lines.size() > maxLines ? lines.subList(0, maxLines) : lines;
    }

    /** Draws wrapped lines from {@link #wrap}; returns the height used. */
    public static float lines(GuiGraphics g, List<FormattedText> lines, float size, float lineHeight, float x, float top, int argb, Align align) {
        float scale = size / TitleFonts.EM;
        float y = top;
        for (FormattedText line : lines) {
            float width = font().getSplitter().stringWidth(line) * scale;
            float left = align == Align.CENTER ? x - width / 2 : align == Align.RIGHT ? x - width : x;
            var pose = g.pose();
            pose.pushPose();
            pose.translate(left, y, 0);
            pose.scale(scale, scale, 1);
            FormattedCharSequence sequence = Language.getInstance().getVisualOrder(line);
            g.drawString(font(), sequence, 0, 0, argb, false);
            pose.popPose();
            y += lineHeight;
        }
        return y - top;
    }

    /** The Achievements screen's panel: rim, plum gradient, orange top bar. */
    public static void panel(GuiGraphics g, int left, int top, int right, int bottom) {
        g.fill(left - 1, top - 1, right + 1, bottom + 1, RIM);
        g.fillGradient(left, top, right, bottom, PANEL_TOP, PANEL_BOTTOM);
        g.fill(left, top, right, top + 2, HOT);
    }

    /** A key cap such as {@code [Ctrl + U]}: dark plate, light rim, the key in the label family. Returns its width. */
    public static float keyCap(GuiGraphics g, Component key, float size, float x, float top, Align align) {
        float textW = width(key, "label", size);
        float w = textW + size * 0.9f;
        float h = size * 1.45f;
        float left = align == Align.CENTER ? x - w / 2 : align == Align.RIGHT ? x - w : x;
        TitlePainter.roundedBar(g, left, top - h * 0.18f, w, h, 0xFF6D5A72);
        TitlePainter.roundedBar(g, left + 0.75f, top - h * 0.18f + 0.75f, w - 1.5f, h - 1.5f, 0xFF1E1520);
        text(g, key, "label", size, left + w / 2, top + size * 0.04f, PEACH, Align.CENTER);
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
            TitlePainter.disc(g, cx, cy, w * 0.85f, TitlePainter.alpha(0.35f * glow, 0xff7300), TitlePainter.alpha(0, 0xff7300));
        }
        TitlePainter.hex(g, cx, cy + w * 0.05f, w, h, 0xFF120A19, 0xFF07040A);
        if (lit) {
            TitlePainter.hex(g, cx, cy, w, h, 0xFFFFB36B, 0xFFA34400);
        } else {
            TitlePainter.hex(g, cx, cy, w, h, TitlePainter.alpha(0.62f, 0xd6c4ec), TitlePainter.alpha(0.85f, 0x0a0410));
        }
        TitlePainter.hex(g, cx, cy, w - 3.5f, h - 3f, 0xFF2F2140, 0xFF1A1025);
    }

    public static float clamp01(float v) {
        return Math.max(0, Math.min(1, v));
    }

    public static float easeOut(float x) {
        return 1 - (float) Math.pow(1 - clamp01(x), 3);
    }
}
