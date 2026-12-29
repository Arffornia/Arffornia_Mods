package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.client.accelerator.AcceleratorRenderTypes;
import fr.thegostsniperfr.arffornia.rocket.RocketSmoke;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * The show while an Iris shader pack is on. A pack replaces the game's own shaders and knows nothing of ours, so this
 * path only uses the game's: one draw per moving part and per paint on it, and the smoke of the small level rebuilt each frame. Dearer
 * than {@link RocketRenderer}, for players whose card already runs a shader pack.
 */
final class RocketPackRenderer {
    static final int PUFFS = RocketQuality.SMALL.puffs;
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final float[] FLAME_AT = {0, 0.2F, 0.5F, 0.8F, 1};
    private static final int FLAME_SIDES = 8;
    private static final Matrix4f part = new Matrix4f();
    private static final Vector3f axis = new Vector3f(), side = new Vector3f(), other = new Vector3f();

    private RocketPackRenderer() {
    }

    static int model(RocketMesh mesh, TeamColour colour, ResourceLocation texture, Matrix4f view, Matrix4f projection) {
        RenderType type = RenderType.entityCutout(texture);
        type.setupRenderState();
        ShaderInstance shader = RenderSystem.getShader();
        VertexBuffer buffer = mesh.byPart();
        int draws = 0;
        int index = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().asGLType;
        int bytes = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().bytes;
        for (int i = 0; i < mesh.matrices(); i++) {
            if (mesh.world(i).m11() == 0 && mesh.world(i).m00() == 0 && mesh.world(i).m22() == 0) {
                continue;
            }
            for (RocketModel.Paint paint : RocketModel.Paint.values()) {
                int quads = mesh.quads(i, paint);
                if (quads == 0) {
                    continue;
                }
                int tint = paint == RocketModel.Paint.TEAM ? colour.rgb : paint == RocketModel.Paint.INK ? colour.ink : 0xFFFFFF;
                RenderSystem.setShaderColor((tint >> 16 & 0xFF) / 255F, (tint >> 8 & 0xFF) / 255F, (tint & 0xFF) / 255F, 1);
                shader.setDefaultUniforms(VertexFormat.Mode.QUADS, part.set(view).mul(mesh.world(i)), projection, Minecraft.getInstance().getWindow());
                shader.apply();
                buffer.bind();
                GlStateManager._drawElements(GL11.GL_TRIANGLES, quads * 6, index, (long) mesh.first(i, paint) * 6 * bytes);
                draws++;
            }
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
        shader.clear();
        VertexBuffer.unbind();
        type.clearRenderState();
        return draws;
    }

    /** Same motion as rocket_puffs.vsh, without its noise. */
    static int smoke(RocketSmoke smoke, double seconds, float loop, float vent, Matrix4f view, int first, int end, float[] lights, float[] glow, float from, float whole) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        int drawn = 0;
        float[] p = smoke.puffs;
        for (int i = first * RocketSmoke.STRIDE; i < end * RocketSmoke.STRIDE; i += RocketSmoke.STRIDE) {
            float age = (float) (seconds - p[i + 3]), life = p[i + 7], seed = p[i + 12];
            if (loop > 0) {
                age = Mth.positiveModulo(age, loop);
            }
            if (age < 0 || age >= life || loop > 0 && Mth.frac(seed * 7.31F) > vent) {
                continue;
            }
            float u = age / life, drag = p[i + 10], weight = p[i + 11], reach = (1 - (float) Math.exp(-drag * age)) / drag;
            int kind = (int) p[i + 13];
            float size = Mth.lerp(Mth.sqrt(u), p[i + 8], p[i + 9]) * (0.7F + 0.6F * seed) * (1 - Mth.square(Math.max(0, u - 0.45F) / 0.55F));
            float x = p[i] + p[i + 4] * reach, z = p[i + 2] + p[i + 6] * reach;
            float y = Math.max(p[i + 14] + size * 0.4F, p[i + 1] + p[i + 5] * reach - 0.5F * weight * age * age / (1 + age * Math.abs(weight) * 0.06F));
            if (y < Mth.lerp(seed, from, whole)) {
                continue;
            }
            if (p[i + 15] > 0 && y < p[i + 14] + 2.5F) {
                float along = Mth.sqrt(p[i + 4] * p[i + 4] + p[i + 6] * p[i + 6]) + 0.01F;
                x += p[i + 4] / along * p[i + 15] * age;
                z += p[i + 6] / along * p[i + 15] * age;
            }
            cube(builder, x, y, z, size / 2, colour(kind, u, seed), kind == RocketSmoke.FIRE || kind == RocketSmoke.SPARK || lit(x, y, z, lights) ? LightTexture.FULL_BRIGHT : LightTexture.FULL_SKY);
            drawn++;
        }
        draw(builder.build(), RenderType.entityCutoutNoCull(WHITE), view);
        return drawn;
    }

    private static boolean lit(float x, float y, float z, float[] lights) {
        for (int i = 0; i < lights.length; i += 4) {
            if (lights[i + 3] > 0.3F && Mth.square(lights[i] - x) + Mth.square(lights[i + 1] - y) + Mth.square(lights[i + 2] - z) < 60) {
                return true;
            }
        }
        return false;
    }

    private static int colour(int kind, float u, float seed) {
        float tone = 0.9F + 0.1F * seed;
        return switch (kind) {
            case RocketSmoke.WATER, RocketSmoke.ICE -> FastColor.ARGB32.colorFromFloat(1, 0.7F * tone, 0.88F * tone, 0.96F * tone);
            case RocketSmoke.FIRE, RocketSmoke.SPARK -> FastColor.ARGB32.colorFromFloat(1, 1, 0.85F - 0.6F * u, 0.45F - 0.4F * u);
            default -> FastColor.ARGB32.colorFromFloat(1, (0.95F - 0.2F * u) * tone, (0.935F - 0.2F * u) * tone, (0.91F - 0.2F * u) * tone);
        };
    }

    private static void cube(BufferBuilder b, float x, float y, float z, float h, int colour, int light) {
        for (int s = 0; s < 6; s++) {
            int nx = s == 0 ? 1 : s == 1 ? -1 : 0, ny = s == 2 ? 1 : s == 3 ? -1 : 0, nz = s == 4 ? 1 : s == 5 ? -1 : 0;
            int ux = ny != 0 || nz != 0 ? 1 : 0, uz = nx != 0 ? 1 : 0;
            int vx = ny * uz, vy = nz * ux - nx * uz, vz = -ny * ux;
            for (int c = 0; c < 4; c++) {
                float i = c == 0 || c == 3 ? -h : h, j = c < 2 ? -h : h;
                b.addVertex(x + nx * h + ux * i + vx * j, y + ny * h + vy * j, z + nz * h + uz * i + vz * j, colour, c == 0 || c == 3 ? 0 : 1, c < 2 ? 0 : 1,
                        OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
            }
        }
    }

    static void flames(float[] flames, float[] glow, Matrix4f view) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int f = 0; f < flames.length; f += 12) {
            if (flames[f + 7] <= 0.01F) {
                continue;
            }
            axis.set(flames[f + 4], flames[f + 5], flames[f + 6]);
            axis.cross(0, 0, 1, side).normalize();
            axis.cross(side, other);
            for (int layer = 0; layer < 2; layer++) {
                float radius = flames[f + 8] * (layer == 0 ? 1.2F : 0.6F), length = flames[f + 3] * (layer == 0 ? 1 : 0.7F);
                for (int r = 0; r + 1 < FLAME_AT.length; r++) {
                    for (int s = 0; s < FLAME_SIDES; s++) {
                        flamePoint(b, flames, f, s, r, radius, length, layer, glow);
                        flamePoint(b, flames, f, s + 1, r, radius, length, layer, glow);
                        flamePoint(b, flames, f, s + 1, r + 1, radius, length, layer, glow);
                        flamePoint(b, flames, f, s, r + 1, radius, length, layer, glow);
                    }
                }
            }
        }
        draw(b.build(), AcceleratorRenderTypes.GLOW, view);
    }

    private static void flamePoint(BufferBuilder b, float[] flames, int f, int s, int r, float radius, float length, int layer, float[] glow) {
        float v = FLAME_AT[r], wide = radius * (1 + v * 0.5F - v * v * 1.2F), angle = Mth.TWO_PI * s / FLAME_SIDES;
        float c = Mth.cos(angle) * wide, d = Mth.sin(angle) * wide, power = flames[f + 7] * (1 - v) * (layer == 0 ? 0.5F : 0.8F), white = layer * 0.6F;
        b.addVertex(flames[f] + axis.x * v * length + side.x * c + other.x * d, flames[f + 1] + axis.y * v * length + side.y * c + other.y * d,
                        flames[f + 2] + axis.z * v * length + side.z * c + other.z * d)
                .setColor(Mth.lerp(white, glow[0], 1), Mth.lerp(white, glow[1], 1), Mth.lerp(white, glow[2], 1), power);
    }

    private static void draw(@org.jetbrains.annotations.Nullable MeshData mesh, RenderType type, Matrix4f view) {
        if (mesh == null) {
            return;
        }
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(view);
        RenderSystem.applyModelViewMatrix();
        type.setupRenderState();
        BufferUploader.drawWithShader(mesh);
        type.clearRenderState();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }
}
