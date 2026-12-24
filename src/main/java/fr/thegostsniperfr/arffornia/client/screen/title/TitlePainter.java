package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/**
 * Flat-colour shapes the GUI API lacks: hexagons, discs and round-ended bars with vertical or radial gradients,. Coordinates are in the current pose (design pixels).
 */
public final class TitlePainter {
    private static final float[][] HEX = { { -0.5f, 0f }, { -0.25f, -0.5f }, { 0.25f, -0.5f }, { 0.5f, 0f }, { 0.25f, 0.5f }, { -0.25f, 0.5f } };

    private TitlePainter() {}

    private static BufferBuilder begin() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void end(GuiGraphics g, BufferBuilder buffer) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
    }

    /** Flat-top hexagon of {@code w} x {@code h} centred on (cx, cy), {@code top} to {@code bottom} gradient. */
    public static void hex(GuiGraphics g, float cx, float cy, float w, float h, int top, int bottom) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = begin();
        int mid = lerp(top, bottom, 0.5f);
        for (int i = 0; i < 6; i++) {
            float[] p = HEX[i], q = HEX[(i + 1) % 6];
            b.addVertex(m, cx, cy, 0).setColor(mid);
            b.addVertex(m, cx + p[0] * w, cy + p[1] * h, 0).setColor(lerp(top, bottom, p[1] + 0.5f));
            b.addVertex(m, cx + q[0] * w, cy + q[1] * h, 0).setColor(lerp(top, bottom, q[1] + 0.5f));
        }
        end(g, b);
    }

    /** Disc fading from {@code inner} at the centre to {@code outer} at radius r. */
    public static void disc(GuiGraphics g, float cx, float cy, float r, int inner, int outer) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = begin();
        int n = 40;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            b.addVertex(m, cx, cy, 0).setColor(inner);
            b.addVertex(m, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, 0).setColor(outer);
            b.addVertex(m, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, 0).setColor(outer);
        }
        end(g, b);
    }

    /** Horizontal bar with round ends, {@code w} x {@code h} from its top-left corner. */
    public static void roundedBar(GuiGraphics g, float x, float y, float w, float h, int colour) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = begin();
        float r = Math.min(h, w) / 2, cy = y + h / 2, left = x + r, right = x + w - r;
        if (right > left) {
            b.addVertex(m, left, y, 0).setColor(colour);
            b.addVertex(m, right, y, 0).setColor(colour);
            b.addVertex(m, right, y + h, 0).setColor(colour);
            b.addVertex(m, left, y, 0).setColor(colour);
            b.addVertex(m, right, y + h, 0).setColor(colour);
            b.addVertex(m, left, y + h, 0).setColor(colour);
        }
        int n = 8;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI / 2 + Math.PI * i / n, a1 = Math.PI / 2 + Math.PI * (i + 1) / n;
            b.addVertex(m, left, cy, 0).setColor(colour);
            b.addVertex(m, left + (float) Math.cos(a0) * r, cy - (float) Math.sin(a0) * r, 0).setColor(colour);
            b.addVertex(m, left + (float) Math.cos(a1) * r, cy - (float) Math.sin(a1) * r, 0).setColor(colour);
            b.addVertex(m, right, cy, 0).setColor(colour);
            b.addVertex(m, right - (float) Math.cos(a0) * r, cy - (float) Math.sin(a0) * r, 0).setColor(colour);
            b.addVertex(m, right - (float) Math.cos(a1) * r, cy - (float) Math.sin(a1) * r, 0).setColor(colour);
        }
        end(g, b);
    }

    public static int lerp(int a, int b, float k) {
        k = Math.max(0, Math.min(1, k));
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = (a >>> shift) & 0xff, cb = (b >>> shift) & 0xff;
            out |= Math.round(ca + (cb - ca) * k) << shift;
        }
        return out;
    }

    public static int argb(int a, int rgb) {
        return (a & 0xff) << 24 | (rgb & 0xffffff);
    }

    public static int alpha(float a, int rgb) {
        return argb(Math.round(Math.max(0, Math.min(1, a)) * 255), rgb);
    }

}
