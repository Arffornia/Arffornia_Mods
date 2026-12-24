package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * The yellow line drawn upright once into a picture, then shown tilted: glyphs are not filtered in the game, so text
 * turned directly has torn edges. Twice the size on screen, premultiplied alpha.
 */
final class SplashPicture implements AutoCloseable {
    private static final int YELLOW = 0xffffff55, SHADOW = 0xff3f3f15, SUPERSAMPLE = 2;
    @Nullable private RenderTarget target;
    private String key = "";
    private int width, height;

    /** {@code pixels}: physical pixels an em on screen. Call before anything of the frame is batched. */
    void prepare(GuiGraphics g, List<String> lines, int pixels) {
        String wanted = pixels + "|" + String.join("\n", lines);
        if (target != null && wanted.equals(key)) return;
        close();
        key = wanted;
        int raster = TitleFonts.pixelTier(pixels * SUPERSAMPLE), step = Math.round(raster * SplashLayout.LINE_HEIGHT), drop = Math.max(1, raster / 12);
        float widest = (float) lines.stream().mapToDouble(l -> TitleCanvas.physicalWidth(l, TitleCanvas.DISPLAY, raster)).max().orElse(1);
        width = (int) Math.ceil(widest) + 2 * raster;
        height = step * lines.size() + 2 * raster;
        g.flush();
        target = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, width, height, 0, -1000, 1000), VertexSorting.ORTHOGRAPHIC_Z);
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        float scale = raster / TitleFonts.EM;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                int offset = pass == 0 ? drop : 0;
                int left = Math.round((width - TitleCanvas.physicalWidth(line, TitleCanvas.DISPLAY, raster)) / 2) + offset;
                float middle = raster + step * (i + 0.5f), baseline = Math.round(middle + raster * 0.35f) + offset;
                Matrix4f m = new Matrix4f().translate(left, baseline - fr.thegostsniperfr.arffornia.client.gui.FontMetrics.BASELINE * scale, 0).scale(scale, scale, 1);
                TitleCanvas.font().drawInBatch(TitleCanvas.sequence(line, TitleCanvas.DISPLAY, raster), 0, 0, pass == 0 ? SHADOW : YELLOW, false, m, g.bufferSource(),
                        Font.DisplayMode.NORMAL, 0, 0xf000f0);
            }
            g.bufferSource().endBatch();
        }
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        target.setFilterMode(GL11.GL_LINEAR);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** Tilted around the physical point (cx, cy). */
    void draw(TitleCanvas canvas, float cx, float cy, float scale, float alpha) {
        if (target == null) return;
        double a = Math.toRadians(SplashLayout.ANGLE_DEGREES);
        float s = scale / SUPERSAMPLE, hw = width * s / 2, hh = height * s / 2, c = (float) Math.cos(a), n = (float) Math.sin(a);
        float[] corners = { -hw, -hh, -hw, hh, hw, hh, hw, -hh }, xy = new float[8];
        for (int i = 0; i < 8; i += 2) {
            xy[i] = cx + corners[i] * c - corners[i + 1] * n;
            xy[i + 1] = cy + corners[i] * n + corners[i + 1] * c;
        }
        canvas.quad(target.getColorTextureId(), xy, 0, 1, 1, 0, alpha);
    }

    @Override
    public void close() {
        if (target != null) target.destroyBuffers();
        target = null;
        key = "";
    }
}
