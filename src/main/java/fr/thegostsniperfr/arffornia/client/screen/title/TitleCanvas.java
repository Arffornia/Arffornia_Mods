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
 * order allows, texts all together at the end of the frame.
 */
final class TitleCanvas extends TitlePen {
    private final GuiGraphics graphics;
    private final Matrix4f matrix;
    private final List<Runnable> texts = new ArrayList<>();
    @Nullable private BufferBuilder batch;
    /** The open batch's texture; 0 for plain shapes. */
    private int texture;

    TitleCanvas(GuiGraphics graphics, float k) {
        this.graphics = graphics;
        this.k = k;
        float toGui = 1 / (float) Minecraft.getInstance().getWindow().getGuiScale();
        this.matrix = new Matrix4f(graphics.pose().last().pose()).scale(toGui, toGui, 1);
        graphics.flush();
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

    @Override
    void triangle(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2) {
        open(0);
        vertex(x0, y0, c0);
        vertex(x1, y1, c1);
        vertex(x2, y2, c2);
    }

    // ---------------------------------------------------------------- pictures

    /** Premultiplied pictures. */
    @Override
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

    @Override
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
