package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

import java.util.List;

/** Text in Minecraft's own font at its own size, for the screens the owner wants closest to the game's. */
public final class PixelText {
    public static final int LINE = 9;
    /** The height of a capital; what a line centred in a box is centred by. */
    private static final int CAP = 7;

    private PixelText() {
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Measured with the splitter, never {@code Font.width}, which Emojiful replaces. */
    public static int width(FormattedText text) {
        return (int) Math.ceil(font().getSplitter().stringWidth(text));
    }

    public static void text(GuiGraphics g, FormattedText text, int x, int y, int colour, TutorialPaint.Align align) {
        draw(g, text, x, y, colour, align, true);
    }

    private static void draw(GuiGraphics g, FormattedText text, int x, int y, int colour, TutorialPaint.Align align, boolean shadow) {
        int left = switch (align) {
            case LEFT -> x;
            case CENTER -> x - width(text) / 2;
            case RIGHT -> x - width(text);
        };
        GuiLint.align(align.name().toLowerCase(java.util.Locale.ROOT));
        g.drawString(font(), Language.getInstance().getVisualOrder(text), left, y, colour, shadow);
    }

    /** A label in the middle of a box; dark text on a bright plate goes without a shadow. */
    public static void centred(GuiGraphics g, FormattedText text, int x, int y, int w, int h, int colour) {
        draw(g, text, x + w / 2, y + (h - CAP + 1) / 2, colour, TutorialPaint.Align.CENTER, colour != ArfTokens.ON_ACCENT);
    }

    /** {@code text} itself when it fits, else its start and an ellipsis. */
    public static Component fit(Component text, int width) {
        if (width(text) <= width) {
            return text;
        }
        GuiLint.truncated(text.getString(), "label");
        int room = width - width(Component.translatable("gui.arffornia.ellipsis", ""));
        return Component.translatable("gui.arffornia.ellipsis", font().getSplitter().plainHeadByWidth(text.getString(), room, Style.EMPTY).stripTrailing());
    }

    public static List<FormattedText> wrap(Component text, int width, int maxLines) {
        List<FormattedText> lines = font().getSplitter().splitLines(text, width, Style.EMPTY);
        GuiLint.wrapped(text.getString(), lines);
        if (lines.size() > maxLines) {
            GuiLint.truncated(text.getString(), "body");
            return lines.subList(0, maxLines);
        }
        return lines;
    }

    /** Draws lines one under the other and returns the height they take. */
    public static int lines(GuiGraphics g, List<FormattedText> lines, int x, int y, int colour) {
        for (int i = 0; i < lines.size(); i++) {
            text(g, lines.get(i), x, y + i * LINE, colour, TutorialPaint.Align.LEFT);
        }
        return lines.size() * LINE;
    }
}
