package fr.thegostsniperfr.arffornia.earlywindow;

import static org.lwjgl.opengl.GL32C.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.fml.earlydisplay.ElementShader;
import net.neoforged.fml.earlydisplay.SimpleBufferBuilder;

/** The title screen's pen with FML's early shader and buffers: same shapes, same pictures, same fonts, before Minecraft exists. */
final class EarlyPen extends TitlePen implements AutoCloseable {
    // Above the 12 units Minecraft's GlStateManager tracks, so the overlay phase cannot clobber them.
    private static final int UNIT = 20;
    private static final Map<String, String> FILES = Map.of(
            DISPLAY, "chakra_petch_bold.ttf", BODY, "instrument_sans_medium.ttf", STRONG, "instrument_sans_semibold.ttf");
    private static final int YELLOW = 0xffffff55, YELLOW_SHADOW = 0xff3f3f15;

    private final SimpleBufferBuilder bb = new SimpleBufferBuilder(1 << 16);
    private final Map<String, EarlyFont> fonts = new HashMap<>();
    private final int[] alphabet;
    private ElementShader shader;
    private boolean shapes;

    EarlyPen(int[] alphabet) {
        this.alphabet = alphabet;
    }

    void begin(ElementShader elementShader, float scale) {
        shader = elementShader;
        k = scale;
        ox = 0;
        oy = 0;
        glActiveTexture(GL_TEXTURE0 + UNIT);
    }

    void end() {
        flush();
        glBindTexture(GL_TEXTURE_2D, 0);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    }

    /** Drops the glyphs, for a window of another size. */
    void forgetFonts() {
        fonts.values().forEach(EarlyFont::close);
        fonts.clear();
    }

    private void flush() {
        if (!shapes) return;
        shapes = false;
        blend(GL_SRC_ALPHA);
        shader.updateRenderTypeUniform(ElementShader.RenderType.BAR);
        bb.draw();
    }

    /** The framebuffer stays opaque: NeoForge's overlay blends it by its alpha, which would darken the picture. */
    private static void blend(int source) {
        glBlendFuncSeparate(source, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
    }

    private void textured(int texture, ElementShader.RenderType type, int blend, Runnable vertices) {
        flush();
        glBindTexture(GL_TEXTURE_2D, texture);
        shader.updateTextureUniform(UNIT);
        shader.updateRenderTypeUniform(type);
        blend(blend);
        bb.begin(SimpleBufferBuilder.Format.POS_TEX_COLOR, SimpleBufferBuilder.Mode.QUADS);
        vertices.run();
        bb.draw();
    }

    @Override
    void triangle(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2) {
        if (!shapes) {
            shapes = true;
            bb.begin(SimpleBufferBuilder.Format.POS_TEX_COLOR, SimpleBufferBuilder.Mode.TRIANGLES);
        }
        vertex(x0, y0, 0, 0, abgr(c0));
        vertex(x1, y1, 0, 0, abgr(c1));
        vertex(x2, y2, 0, 0, abgr(c2));
    }

    private void vertex(float x, float y, float u, float v, int abgr) {
        bb.pos(x, y).tex(u, v).colour(abgr).endVertex();
    }

    /** FML's vertex colour is packed little-endian RGBA. */
    static int abgr(int argb) {
        return argb & 0xff00ff00 | (argb & 0xff) << 16 | argb >>> 16 & 0xff;
    }

    @Override
    void quad(int id, float[] xy, float u0, float v0, float u1, float v1, float alpha) {
        if (id == 0 || alpha <= 0) return;
        int a = Math.round(Math.min(1, alpha) * 255), c = a << 24 | a << 16 | a << 8 | a;
        textured(id, ElementShader.RenderType.TEXTURE, GL_ONE, () -> {
            vertex(xy[0], xy[1], u0, v0, c);
            vertex(xy[6], xy[7], u1, v0, c);
            vertex(xy[2], xy[3], u0, v1, c);
            vertex(xy[4], xy[5], u1, v1, c);
        });
    }

    private EarlyFont font(String family, int pixels) {
        return fonts.computeIfAbsent(family + pixels, key -> new EarlyFont(FILES.get(family), pixels, alphabet));
    }

    float width(String text, String family, int pixels) {
        return font(family, pixels).width(text);
    }

    private int raster(float size, float min) {
        return Math.round(Math.max(min, Math.max(6, Math.round(size * k))));
    }

    @Override
    void text(String text, String family, float size, float min, float x, float y, int argb, Align align, float tracking, int shadow) {
        if (text.isEmpty()) return;
        int raster = raster(size, min), gap = Math.round(tracking * raster);
        EarlyFont font = font(family, raster);
        List<String> pieces = gap == 0 ? List.of(text) : text.codePoints().mapToObj(Character::toString).toList();
        float width = gap == 0 ? font.width(text) : -gap;
        if (gap != 0) for (String letter : pieces) width += Math.round(font.width(letter)) + gap;
        int left = Math.round(x(x) - switch (align) {
            case LEFT -> 0;
            case CENTER -> width / 2;
            case RIGHT -> width;
        });
        int baseline = Math.round(y(y) + raster * 0.35f), drop = Math.max(1, Math.round(raster / 12f));
        textured(font.texture(), ElementShader.RenderType.FONT, GL_SRC_ALPHA, () -> {
            for (int pass = shadow == 0 ? 1 : 0; pass < 2; pass++) {
                int offset = pass == 0 ? drop : 0, at = left + offset;
                for (String piece : pieces) {
                    font.draw(bb, piece, at, baseline + offset, abgr(pass == 0 ? shadow : argb), 0, 0, 0, 1);
                    at += Math.round(font.width(piece)) + gap;
                }
            }
        });
    }

    /** The yellow line of the day, tilted around the design point (x, y) as the title screen does it. */
    void splash(SplashLayout splash, float x, float y, float pulse) {
        // Twice the size on screen, like the title screen's own picture of it.
        int pixels = 2 * Math.max(8, Math.round(splash.size() * k)), step = Math.round(pixels * SplashLayout.LINE_HEIGHT), drop = Math.max(1, pixels / 12);
        EarlyFont font = font(DISPLAY, pixels);
        float cx = x(x), cy = y(y);
        textured(font.texture(), ElementShader.RenderType.FONT, GL_SRC_ALPHA, () -> {
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < splash.lines().size(); i++) {
                    String line = splash.lines().get(i);
                    float offset = pass == 0 ? drop : 0, left = cx - font.width(line) / 2 + offset;
                    float baseline = cy + step * (i + 0.5f - splash.lines().size() / 2f) + pixels * 0.35f + offset;
                    font.draw(bb, line, left, baseline, abgr(pass == 0 ? YELLOW_SHADOW : YELLOW), cx, cy, SplashLayout.ANGLE_DEGREES, pulse / 2);
                }
            }
        });
    }

    @Override
    public void close() {
        forgetFonts();
        bb.close();
    }
}
