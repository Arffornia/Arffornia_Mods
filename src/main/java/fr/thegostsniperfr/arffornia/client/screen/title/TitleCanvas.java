package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

/**
 * Draws the title screen in physical pixels, whatever the GUI scale: shapes and pictures go out in as few batches as their
 * order allows, texts all together at the end of the frame. Coordinates are design pixels through {@link #k}, {@link #ox}
 * and {@link #oy}; colours are ARGB.
 */
final class TitleCanvas {
    enum Align { LEFT, CENTER, RIGHT }

    static final String DISPLAY = "display", ACTION = "action", BODY = "text", STRONG = "text_strong";

    private final GuiGraphics graphics;
    private final Matrix4f matrix;
    private final List<Runnable> texts = new ArrayList<>();
    @Nullable private BufferBuilder batch;
    /** The open batch's texture; 0 for plain shapes. */
    private int texture;
    float k, ox, oy;

    TitleCanvas(GuiGraphics graphics, float k) {
        this.graphics = graphics;
        this.k = k;
        float toGui = 1 / (float) Minecraft.getInstance().getWindow().getGuiScale();
        this.matrix = new Matrix4f(graphics.pose().last().pose()).scale(toGui, toGui, 1);
        graphics.flush();
    }

    float x(float v) {
        return ox + v * k;
    }

    float y(float v) {
        return oy + v * k;
    }

    /** Runs {@code draw} with everything {@code scale} times as large around the design point (x, y). */
    void scaled(float x, float y, float scale, Runnable draw) {
        float keepK = k, keepX = ox, keepY = oy;
        ox += x * k * (1 - scale);
        oy += y * k * (1 - scale);
        k *= scale;
        draw.run();
        k = keepK;
        ox = keepX;
        oy = keepY;
    }

    // ---------------------------------------------------------------- shapes

    private void open(int wanted) {
        if (batch != null && texture == wanted) return;
        flush();
        texture = wanted;
        batch = wanted == 0
                ? Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR)
                : Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private void flush() {
        if (batch == null) return;
        var mesh = batch.build();
        batch = null;
        if (mesh == null) return;
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        if (texture == 0) {
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        } else {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texture);
        }
        BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
    }

    private void vertex(float px, float py, int argb) {
        batch.addVertex(matrix, px, py, 0).setColor(argb);
    }

    /** A convex polygon, x and y pairs. */
    void poly(int argb, float... xy) {
        open(0);
        for (int i = 2; i + 3 < xy.length; i += 2) {
            vertex(x(xy[0]), y(xy[1]), argb);
            vertex(x(xy[i]), y(xy[i + 1]), argb);
            vertex(x(xy[i + 2]), y(xy[i + 3]), argb);
        }
    }

    void rect(float x, float y, float w, float h, int argb) {
        gradient(x, y, w, h, argb, argb, false);
    }

    void gradient(float x, float y, float w, float h, int from, int to, boolean horizontal) {
        open(0);
        float x0 = Math.round(x(x)), x1 = Math.round(x(x + w)), y0 = Math.round(y(y)), y1 = Math.round(y(y + h));
        int right = horizontal ? to : from, left = horizontal ? from : to;
        vertex(x0, y0, from);
        vertex(x1, y0, right);
        vertex(x1, y1, to);
        vertex(x0, y0, from);
        vertex(x1, y1, to);
        vertex(x0, y1, left);
    }

    /** A soft patch: {@code alpha} of the colour in the middle, nothing at {@code r}, no visible edge. */
    void glow(float cx, float cy, float r, int rgb, float alpha) {
        open(0);
        int rings = 10, sides = 48;
        for (int i = 0; i < rings; i++) {
            int inner = ringColour(rgb, alpha, i / (float) rings), outer = ringColour(rgb, alpha, (i + 1) / (float) rings);
            float r0 = r * k * i / rings, r1 = r * k * (i + 1) / rings, px = x(cx), py = y(cy);
            for (int j = 0; j < sides; j++) {
                double a = Math.PI * 2 * j / sides, b = Math.PI * 2 * (j + 1) / sides;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
                vertex(px + ca * r0, py + sa * r0, inner);
                vertex(px + ca * r1, py + sa * r1, outer);
                vertex(px + cb * r1, py + sb * r1, outer);
                vertex(px + ca * r0, py + sa * r0, inner);
                vertex(px + cb * r1, py + sb * r1, outer);
                vertex(px + cb * r0, py + sb * r0, inner);
            }
        }
    }

    private static int ringColour(int rgb, float alpha, float u) {
        return TitlePainter.alpha(alpha * (1 - u * u * (3 - 2 * u)), rgb);
    }

    // ---------------------------------------------------------------- pictures

    /** The part (u0, v0)-(u1, v1) of a premultiplied picture; nothing while it is loading. */
    void image(int id, float x, float y, float w, float h, float u0, float v0, float u1, float v1, float alpha) {
        float x0 = x(x), y0 = y(y), x1 = x(x + w), y1 = y(y + h);
        quad(id, new float[] { x0, y0, x0, y1, x1, y1, x1, y0 }, u0, v0, u1, v1, alpha);
    }

    void image(int id, float x, float y, float w, float h, float alpha) {
        image(id, x, y, w, h, 0, 0, 1, 1, alpha);
    }

    /** Physical corners: upper left, lower left, lower right, upper right. */
    void quad(int id, float[] xy, float u0, float v0, float u1, float v1, float alpha) {
        if (id == 0 || alpha <= 0) return;
        open(id);
        int a = Math.round(Math.min(1, alpha) * 255), c = a << 24 | a << 16 | a << 8 | a;
        batch.addVertex(matrix, xy[0], xy[1], 0).setUv(u0, v0).setColor(c);
        batch.addVertex(matrix, xy[2], xy[3], 0).setUv(u0, v1).setColor(c);
        batch.addVertex(matrix, xy[4], xy[5], 0).setUv(u1, v1).setColor(c);
        batch.addVertex(matrix, xy[6], xy[7], 0).setUv(u1, v0).setColor(c);
    }

    // ---------------------------------------------------------------- text

    /** Whole physical pixels an em: glyphs are not filtered, so each of their texels must cover one screen pixel. */
    int raster(float size, float min) {
        return TitleFonts.pixelTier(Math.max(min, Math.round(size * k)));
    }

    static FormattedCharSequence sequence(String text, String family, int raster) {
        return Language.getInstance().getVisualOrder(FormattedText.of(text, Style.EMPTY.withFont(TitleFonts.pixelFont(family, raster))));
    }

    /** Physical width. From the splitter, never {@code Font.width}: rounded, and replaced by Emojiful. */
    static float physicalWidth(String text, String family, int raster) {
        return font().getSplitter().stringWidth(sequence(text, family, raster)) * raster / TitleFonts.EM;
    }

    float width(String text, String family, float size, float min) {
        return physicalWidth(text, family, raster(size, min)) / k;
    }

    void text(String text, String family, float size, float min, float x, float y, int argb, Align align) {
        text(text, family, size, min, x, y, argb, align, 0, 0);
    }

    /** One line, its capitals centred on {@code y}; {@code tracking} in em, {@code shadow} ARGB or 0. */
    void text(String text, String family, float size, float min, float x, float y, int argb, Align align, float tracking, int shadow) {
        if (text.isEmpty() || argb >>> 24 < 4) return;
        int raster = raster(size, min), gap = Math.round(tracking * raster);
        float width = tracked(text, family, raster, gap);
        int left = Math.round(x(x) - switch (align) {
            case LEFT -> 0;
            case CENTER -> width / 2;
            case RIGHT -> width;
        });
        int baseline = Math.round(y(y) + raster * 0.35f), drop = Math.max(1, Math.round(raster / 12f));
        texts.add(() -> {
            if (shadow != 0) line(text, family, raster, gap, left + drop, baseline + drop, shadow);
            line(text, family, raster, gap, left, baseline, argb);
        });
    }

    float trackedWidth(String text, String family, float size, float min, float tracking) {
        int raster = raster(size, min);
        return tracked(text, family, raster, Math.round(tracking * raster)) / k;
    }

    private static float tracked(String text, String family, int raster, int gap) {
        if (gap == 0) return physicalWidth(text, family, raster);
        float width = 0;
        for (int i = 0; i < text.length(); i++) width += Math.round(physicalWidth(text.substring(i, i + 1), family, raster)) + gap;
        return width - gap;
    }

    private void line(String text, String family, int raster, int gap, int left, int baseline, int argb) {
        if (gap == 0) {
            draw(sequence(text, family, raster), raster, left, baseline, argb);
            return;
        }
        int x = left;
        for (int i = 0; i < text.length(); i++) {
            String letter = text.substring(i, i + 1);
            draw(sequence(letter, family, raster), raster, x, baseline, argb);
            x += Math.round(physicalWidth(letter, family, raster)) + gap;
        }
    }

    private void draw(FormattedCharSequence text, int raster, int left, int baseline, int argb) {
        float scale = raster / TitleFonts.EM;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.last().pose().set(matrix);
        pose.translate(left, baseline - fr.thegostsniperfr.arffornia.client.gui.FontMetrics.BASELINE * scale, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font(), text, 0, 0, argb, false);
        pose.popPose();
    }

    static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Sends what is left, then every text in one batch. */
    @SuppressWarnings("deprecation")
    void finish() {
        flush();
        graphics.drawManaged(() -> texts.forEach(Runnable::run));
    }
}
