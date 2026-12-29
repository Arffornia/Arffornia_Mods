package fr.thegostsniperfr.arffornia.client.gui.lint;

import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.FontMetrics;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Layout recording for the GUI lint ({@code make gui-lint}, {@code tools/gui-lint/}). Inert unless
 * {@code -Darffornia.guiLint=<dir>} is set: then every text run, fill, texture blit and item drawn in a frame, and every
 * box the component kit draws, is kept with its rectangle in GUI pixels (after the pose), its colours and its text size,
 * so a checker can measure overflow, overlap, contrast, size and alignment without looking at pixels it cannot name.
 */
public final class GuiLint {
    public static final String PROPERTY = "arffornia.guiLint";
    private static final boolean ENABLED = System.getProperty(PROPERTY) != null;

    /**
     * One drawn box. {@code size} is the em size in GUI pixels for text; {@code texel} the physical pixels per texel for
     * pixel art (textures, items, the bitmap font), 0 when it does not apply; {@code clip} the scissor, or null. For text,
     * {@code baseline} is where the font puts the baseline and {@code cap} its cap height, both in GUI pixels, and
     * {@code pixelScale} the physical pixels per GUI pixel of the screen's own layout ({@link FitScale}).
     */
    public record Box(int order, String kind, float x, float y, float w, float h, int fg, int bg, String text, float size,
                      boolean interactive, String align, float texel, float[] clip, String font, float baseline, float cap,
                      float pixelScale) {
    }

    /**
     * One TTF glyph quad in physical pixels, with the size of its atlas cell in texels: drawn 1:1, a quad is exactly as many
     * pixels as its cell has texels and starts on a pixel edge, otherwise the unfiltered sampling drops or doubles texels.
     */
    public record Glyph(String text, String font, float x0, float y0, float x1, float y1, float texelsWide, float texelsHigh, int rgb) {
    }

    private static final float FONT_ATLAS = 256;
    private static final List<Box> BOXES = new ArrayList<>();
    private static final List<Glyph> GLYPHS = new ArrayList<>();
    private static boolean recordingGlyphs;
    private static int glyphCodePoint;
    private static ResourceLocation glyphFont = Style.DEFAULT_FONT;
    private static final Deque<float[]> CLIPS = new ArrayDeque<>();
    private static final Map<ResourceLocation, int[]> TEXTURE_SIZES = new HashMap<>();
    private static String align = "left";
    private static int centredDepth;
    private static int decorationDepth;
    private static int overdrawDepth;

    private GuiLint() {
    }

    public static boolean on() {
        return ENABLED;
    }

    public static void beginFrame() {
        BOXES.clear();
        GLYPHS.clear();
        recordingGlyphs = true;
        CLIPS.clear();
        centredDepth = 0;
        decorationDepth = 0;
        overdrawDepth = 0;
        align = "left";
    }

    public static List<Box> boxes() {
        return List.copyOf(BOXES);
    }

    /** The frame's glyphs; glyph recording stops until the next {@link #beginFrame}. */
    public static List<Glyph> takeGlyphs() {
        recordingGlyphs = false;
        List<Glyph> taken = List.copyOf(GLYPHS);
        GLYPHS.clear();
        return taken;
    }

    public static void nextGlyph(int codePoint, ResourceLocation font) {
        glyphCodePoint = codePoint;
        glyphFont = font;
    }

    /** A glyph quad in the pose {@code m}; {@code du}, {@code dv} its atlas cell less the 0.01 texel inset Minecraft leaves on each side. */
    public static void glyph(Matrix4f m, float x1, float y1, float x2, float y2, float du, float dv, float red, float green, float blue) {
        if (!recordingGlyphs || overdrawDepth > 0 || glyphFont.getNamespace().equals("minecraft")) {
            return;
        }
        float[] r = rect(m, x1, y1, x2, y2);
        float gui = guiScale();
        int rgb = (Math.round(red * 255) << 16) | (Math.round(green * 255) << 8) | Math.round(blue * 255);
        GLYPHS.add(new Glyph(new String(Character.toChars(glyphCodePoint)), glyphFont.toString(), r[0] * gui, r[1] * gui, (r[0] + r[2]) * gui,
                (r[1] + r[3]) * gui, Math.round(du * FONT_ATLAS + 0.02f), Math.round(dv * FONT_ATLAS + 0.02f), rgb));
    }

    private static float guiScale() {
        return (float) Minecraft.getInstance().getWindow().getGuiScale();
    }

    private static float[] rect(Matrix4f m, float x1, float y1, float x2, float y2) {
        Vector3f a = m.transformPosition(new Vector3f(x1, y1, 0));
        Vector3f b = m.transformPosition(new Vector3f(x2, y2, 0));
        return new float[] {Math.min(a.x, b.x), Math.min(a.y, b.y), Math.abs(b.x - a.x), Math.abs(b.y - a.y)};
    }

    private static void add(String kind, float[] r, int fg, int bg, String text, float size, boolean interactive, String boxAlign, float texel,
                            String font) {
        add(kind, r, fg, bg, text, size, interactive, boxAlign, texel, font, 0, 0);
    }

    private static void add(String kind, float[] r, int fg, int bg, String text, float size, boolean interactive, String boxAlign, float texel,
                            String font, float baseline, float cap) {
        float[] clip = CLIPS.peek();
        // Drawn only to be measured: nobody sees it.
        if (clip != null && (clip[2] <= 0 || clip[3] <= 0)) {
            return;
        }
        BOXES.add(new Box(BOXES.size(), kind, r[0], r[1], r[2], r[3], fg, bg, text, size, interactive, boxAlign, texel,
                clip == null ? null : clip.clone(), font, baseline, cap, (float) FitScale.pixelScale()));
    }

    /** A box of the component kit, in the current pose. {@code bg} is the surface the box sits on (for borders). */
    public static void box(GuiGraphics g, String kind, float x, float y, float w, float h, int fg, int bg, String text, boolean interactive) {
        if (ENABLED) {
            add(kind, rect(g.pose().last().pose(), x, y, x + w, y + h), fg, bg, text, 0, interactive, "", 0, "");
        }
    }

    /** A scrolled list: its visible rect and the whole content's height, both in the current pose. */
    public static void viewport(GuiGraphics g, float x, float y, float w, float h, float contentHeight) {
        if (ENABLED) {
            float[] r = rect(g.pose().last().pose(), x, y, x + w, y + h);
            float content = contentHeight * r[3] / Math.max(1, h);
            add("viewport", r, 0, 0, String.format(java.util.Locale.ROOT, "%.2f %.2f", content, FitScale.pixelScale()), 0, false, "", 0, "");
        }
    }

    /** Text the kit cut short (an ellipsis, or wrapped lines past the limit): {@code role} is label or body. */
    public static void truncated(String original, String role) {
        if (ENABLED) {
            add("truncated", new float[] {0, 0, 0, 0}, 0, 0, original, 0, false, role, 0, "");
        }
    }

    /** Reports each word of {@code original} that had to be split over two lines because the column is narrower than it. */
    public static void wrapped(String original, List<FormattedText> lines) {
        if (ENABLED) {
            splitWords(original, lines.stream().map(FormattedText::getString).toList()).forEach(word -> truncated(word, "word"));
        }
    }

    static List<String> splitWords(String original, List<String> lines) {
        List<String> split = new ArrayList<>();
        int at = 0;
        for (String line : lines) {
            at += line.length();
            if (at <= 0 || at >= original.length()) {
                break;
            }
            if (Character.isWhitespace(original.charAt(at))) {
                at++;
            } else if (Character.isLetterOrDigit(original.charAt(at)) && Character.isLetterOrDigit(original.charAt(at - 1))) {
                int from = at;
                int to = at;
                while (from > 0 && !Character.isWhitespace(original.charAt(from - 1))) {
                    from--;
                }
                while (to < original.length() && !Character.isWhitespace(original.charAt(to))) {
                    to++;
                }
                split.add(original.substring(from, to));
            }
        }
        return split;
    }

    /** Alignment of the kit's next text run; vanilla text is left unless drawn by {@code drawCenteredString}. */
    public static void align(String next) {
        align = next;
    }

    public static void text(Font font, FormattedCharSequence text, float x, float y, int colour, Matrix4f m) {
        if (!ENABLED || overdrawDepth > 0) {
            return;
        }
        StringBuilder content = new StringBuilder();
        int[] firstColour = {Integer.MIN_VALUE};
        ResourceLocation[] family = {Style.DEFAULT_FONT};
        text.accept((index, style, codePoint) -> {
            content.appendCodePoint(codePoint);
            if (firstColour[0] == Integer.MIN_VALUE && !Character.isWhitespace(codePoint)) {
                TextColor c = style.getColor();
                firstColour[0] = c == null ? colour : (colour & 0xFF000000) | c.getValue();
                family[0] = style.getFont();
            }
            return true;
        });
        if (content.toString().isBlank()) {
            return;
        }
        int fg = firstColour[0] == Integer.MIN_VALUE ? colour : firstColour[0];
        if ((fg & 0xFC000000) == 0) {
            fg |= 0xFF000000;
        }
        boolean ttf = !family[0].getNamespace().equals("minecraft");
        float width = font.getSplitter().stringWidth(text);
        float scale = m.m00();
        float emTop = ttf ? y - FontMetrics.ORIGIN_DROP : y;
        float[] r = rect(m, x, emTop, x + width, emTop + (ttf ? 12 : 8));
        float size = (ttf ? 12 : 9) * m.m11();
        String kind = decorationDepth > 0 ? "item_count" : "text";
        String textAlign = centredDepth > 0 ? "center" : align;
        float baseline = m.transformPosition(new Vector3f(x, y + FontMetrics.BASELINE, 0)).y;
        float cap = (ttf ? FontMetrics.TTF_CAP_HEIGHT : FontMetrics.BITMAP_CAP_HEIGHT) * m.m11();
        add(kind, r, fg, 0, content.toString(), size, false, textAlign, ttf ? 0 : scale * guiScale(), family[0].toString(), baseline, cap);
        align = "left";
    }

    public static void text(Font font, String text, float x, float y, int colour, Matrix4f m) {
        if (ENABLED && text != null) {
            text(font, FormattedCharSequence.forward(text, Style.EMPTY), x, y, colour, m);
        }
    }

    public static void fill(Matrix4f m, int x1, int y1, int x2, int y2, int top, int bottom) {
        if (ENABLED && (top >>> 24) > 0) {
            add("fill", rect(m, x1, y1, x2, y2), 0, top, "", 0, false, "", 0, "");
        }
    }

    public static void blit(Matrix4f m, ResourceLocation texture, int x1, int x2, int y1, int y2, float minU, float maxU) {
        if (!ENABLED) {
            return;
        }
        int[] size = TEXTURE_SIZES.computeIfAbsent(texture, GuiLint::textureSize);
        float texels = Math.abs(maxU - minU) * size[0];
        float[] r = rect(m, x1, y1, x2, y2);
        float texel = texels > 0 ? r[2] * guiScale() / texels : 0;
        add("texture", r, 0, 0, texture.toString(), 0, false, "", texel, "");
    }

    private static int[] textureSize(ResourceLocation texture) {
        GlStateManager._bindTexture(Minecraft.getInstance().getTextureManager().getTexture(texture).getId());
        return new int[] {GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH),
                GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT)};
    }

    public static void item(Matrix4f m, String id, int x, int y) {
        if (ENABLED) {
            float[] r = rect(m, x, y, x + 16, y + 16);
            add("item", r, 0, 0, id, 0, false, "", r[2] / 16 * guiScale(), "");
        }
    }

    /** Clipped copies of text already recorded, drawn over it for a colour gradient: not new text. */
    public static void overdraw(boolean entering) {
        overdrawDepth += entering ? 1 : -1;
    }

    public static void centred(boolean entering) {
        centredDepth += entering ? 1 : -1;
    }

    public static void decorations(boolean entering) {
        decorationDepth += entering ? 1 : -1;
    }

    public static void scissor(int x1, int y1, int x2, int y2) {
        CLIPS.push(new float[] {x1, y1, x2 - x1, y2 - y1});
    }

    public static void popScissor() {
        if (!CLIPS.isEmpty()) {
            CLIPS.pop();
        }
    }

    /** A clickable rectangle in GUI pixels that the kit did not draw (vanilla widgets, slots, hand-made hit boxes). */
    public static void target(String kind, float x, float y, float w, float h, String text) {
        if (ENABLED) {
            add(kind, new float[] {x, y, w, h}, 0, 0, text, 0, true, "", 0, "");
        }
    }

    /** A widget its own buttons lie on, such as a 3D view. Buttons added before it take the click first, so only those may cover it. */
    public interface Surface {
    }

    /** A click target in the current pose (a fitted screen or the HUD). */
    public static void target(GuiGraphics g, String kind, float x, float y, float w, float h, String text) {
        if (ENABLED) {
            add(kind, rect(g.pose().last().pose(), x, y, x + w, y + h), 0, 0, text, 0, true, "", 0, "");
        }
    }
}
