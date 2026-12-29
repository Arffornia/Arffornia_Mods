package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The baked model (tools/rocket/bake.py): one vertex buffer for what never moves, one for everything that does, both
 * uploaded once. The moving parts only get new matrices, so a frame costs two draws and about a hundred matrices.
 * Quads are sorted from the largest to the smallest, so drawing less detail is drawing a shorter prefix.
 */
final class RocketMesh implements AutoCloseable {
    /** The vertex colour of each {@link RocketModel.Paint}: rocket_model.vsh looks at it to pick one of its uniforms. */
    private static final int[] MARKS = {0xFFFFFFFF, 0xFFFF0000, 0xFF00FF00};
    static final int PAINTS = RocketModel.Paint.values().length;

    /** A run of quads in one buffer. */
    static final class Part implements AutoCloseable {
        final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        final float[] sizes;

        private Part(List<RocketModel.Quad> quads) {
            sizes = new float[quads.size()];
            try (ByteBufferBuilder memory = new ByteBufferBuilder(sizes.length * 4 * DefaultVertexFormat.NEW_ENTITY.getVertexSize())) {
                BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                for (int q = 0; q < sizes.length; q++) {
                    RocketModel.Quad quad = quads.get(q);
                    sizes[q] = quad.size();
                    float[] corners = quad.corners();
                    for (int v = 0; v < 20; v += 5) {
                        builder.addVertex(corners[v], corners[v + 1], corners[v + 2]).setColor(MARKS[quad.paint().ordinal()]).setUv(corners[v + 3], corners[v + 4])
                                .setUv1(quad.part(), quad.lamp()).setLight(LightTexture.FULL_SKY).setNormal(quad.nx(), quad.ny(), quad.nz());
                    }
                }
                buffer.bind();
                buffer.upload(builder.buildOrThrow());
                VertexBuffer.unbind();
            }
        }

        /** How many quads are at least this large, in blocks. */
        int atLeast(float size) {
            int low = 0, high = sizes.length;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (sizes[middle] >= size) {
                    low = middle + 1;
                } else {
                    high = middle;
                }
            }
            return low;
        }

        void draw(int quads) {
            if (quads > 0) {
                RenderSystem.drawElements(GL11.GL_TRIANGLES, quads * 6, RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().asGLType);
            }
        }

        @Override
        public void close() {
            buffer.close();
        }
    }

    final RocketModel model;
    final Part fixed;
    final Part moving;
    private final FloatBuffer rows;
    private final List<RocketModel.Quad> quads;
    private final int[] first;
    @Nullable
    private VertexBuffer byPart;

    RocketMesh(int level) throws IOException {
        ResourceLocation baked = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "rocket/level" + level + ".bin");
        try (InputStream in = new BufferedInputStream(Minecraft.getInstance().getResourceManager().open(baked))) {
            model = new RocketModel(in);
        }
        rows = MemoryUtil.memAllocFloat(model.parts() * 12);
        fixed = new Part(model.fixed);
        moving = new Part(model.moving);
        quads = Stream.concat(model.fixed.stream(), model.moving.stream()).sorted(Comparator.comparingInt(RocketMesh::run)).toList();
        first = new int[model.parts() * PAINTS + 1];
        for (RocketModel.Quad quad : quads) {
            first[run(quad) + 1]++;
        }
        for (int i = 0; i + 1 < first.length; i++) {
            first[i + 1] += first[i];
        }
    }

    private static int run(RocketModel.Quad quad) {
        return quad.part() * PAINTS + quad.paint().ordinal();
    }

    /** The same quads part after part and paint after paint, as the game's own shaders want them; built only when a shader pack asks. */
    VertexBuffer byPart() {
        if (byPart == null) {
            byPart = new VertexBuffer(VertexBuffer.Usage.STATIC);
            try (ByteBufferBuilder memory = new ByteBufferBuilder(quads.size() * 4 * DefaultVertexFormat.NEW_ENTITY.getVertexSize())) {
                BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                for (RocketModel.Quad q : quads) {
                    for (int v = 0; v < 20; v += 5) {
                        builder.addVertex(q.corners()[v], q.corners()[v + 1], q.corners()[v + 2]).setColor(-1).setUv(q.corners()[v + 3], q.corners()[v + 4])
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(q.lamp() > 0 ? LightTexture.FULL_BRIGHT : LightTexture.FULL_SKY).setNormal(q.nx(), q.ny(), q.nz());
                    }
                }
                byPart.bind();
                byPart.upload(builder.buildOrThrow());
                VertexBuffer.unbind();
            }
        }
        return byPart;
    }

    int first(int part, RocketModel.Paint paint) {
        return first[part * PAINTS + paint.ordinal()];
    }

    int quads(int part, RocketModel.Paint paint) {
        return first[part * PAINTS + paint.ordinal() + 1] - first(part, paint);
    }

    Matrix4f world(int part) {
        return model.world(part);
    }

    int matrices() {
        return model.parts();
    }

    /** Puts every part in its place for the next draw; see {@link RocketModel#pose}. */
    void pose(RocketPose pose, int phase, float sunk) {
        pose(pose, phase, sunk, false);
    }

    void pose(RocketView site) {
        pose(site.pose, site.phase, site.sunk(), site.isFar);
    }

    private void pose(RocketPose pose, int phase, float sunk, boolean onlyWhatFlies) {
        model.pose(pose, phase, sunk, onlyWhatFlies);
        for (int i = 0; i < model.parts(); i++) {
            Matrix4f m = model.world(i);
            int at = i * 12;
            rows.put(at, m.m00()).put(at + 1, m.m10()).put(at + 2, m.m20()).put(at + 3, m.m30())
                    .put(at + 4, m.m01()).put(at + 5, m.m11()).put(at + 6, m.m21()).put(at + 7, m.m31())
                    .put(at + 8, m.m02()).put(at + 9, m.m12()).put(at + 10, m.m22()).put(at + 11, m.m32());
        }
    }

    void uploadMatrices(int location) {
        GL20.glUniform4fv(location, rows);
    }

    @Override
    public void close() {
        fixed.close();
        moving.close();
        if (byPart != null) {
            byPart.close();
        }
        MemoryUtil.memFree(rows);
    }
}
