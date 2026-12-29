package fr.thegostsniperfr.arffornia.client.playthrough;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The text the last frame drew and where, in GUI pixels: what a player reads on screen, so not what a scissor cuts away. Fed by
 * {@code GuiGraphicsTextMixin} only while a playthrough runs; the playthrough finds what to click by its visible text.
 */
public final class ScreenText {
    public record Drawn(String text, float x0, float y0, float x1, float y1) {
        public float centerX() {
            return (x0 + x1) / 2;
        }

        public float centerY() {
            return (y0 + y1) / 2;
        }
    }

    public static volatile boolean capturing;
    private static List<Drawn> building = new ArrayList<>();
    private static volatile List<Drawn> lastFrame = List.of();

    private ScreenText() {
    }

    public static void record(GuiGraphics graphics, Font font, FormattedCharSequence text, float x, float y) {
        StringBuilder out = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        add(graphics, font, out.toString(), font.width(text), x, y);
    }

    public static void record(GuiGraphics graphics, Font font, String text, float x, float y) {
        add(graphics, font, text, font.width(text), x, y);
    }

    private static void add(GuiGraphics graphics, Font font, String text, int width, float x, float y) {
        if (text.isBlank() || building.size() > 4000) {
            return;
        }
        var matrix = graphics.pose().last().pose();
        Vector4f a = matrix.transform(new Vector4f(x, y, 0, 1));
        Vector4f b = matrix.transform(new Vector4f(x + width, y + font.lineHeight, 0, 1));
        Drawn drawn = new Drawn(text, Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y));
        if (graphics.containsPointInScissor(Math.round(drawn.centerX()), Math.round(drawn.centerY()))) {
            building.add(drawn);
        }
    }

    /** Render thread, at the start of a frame. */
    static void frameStart() {
        lastFrame = List.copyOf(building);
        building = new ArrayList<>();
    }

    static List<Drawn> lastFrame() {
        return lastFrame;
    }
}
