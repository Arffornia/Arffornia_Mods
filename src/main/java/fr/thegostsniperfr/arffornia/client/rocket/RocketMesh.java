package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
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

import java.io.DataInputStream;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;

/**
 * The baked model (tools/rocket/bake.py): one vertex buffer for what never moves, one for everything that does, both
 * uploaded once. The moving parts only get new matrices, so a frame costs two draws and about a hundred matrices.
 * Quads are sorted from the largest to the smallest, so drawing less detail is drawing a shorter prefix.
 */
final class RocketMesh implements AutoCloseable {
    private static final int MAGIC = 0x41524653;
    private static final float RAD = (float) (Math.PI / 180);

    private record Quad(int bone, int lamp, float nx, float ny, float nz, float[] corners) {
    }

    private static final class Quads extends ArrayList<Quad> {
    }

    /** A run of quads in one buffer. */
    static final class Part implements AutoCloseable {
        final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        final float[] sizes;

        private Part(DataInputStream in, Quads kept) throws IOException {
            sizes = new float[in.readInt()];
            try (ByteBufferBuilder memory = new ByteBufferBuilder(sizes.length * 4 * DefaultVertexFormat.NEW_ENTITY.getVertexSize())) {
                BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                for (int q = 0; q < sizes.length; q++) {
                    sizes[q] = in.readFloat();
                    int bone = in.readUnsignedByte(), lamp = in.readUnsignedByte();
                    float nx = in.readFloat(), ny = in.readFloat(), nz = in.readFloat();
                    float[] corners = new float[20];
                    for (int v = 0; v < 20; v++) {
                        corners[v] = in.readFloat();
                    }
                    kept.add(new Quad(bone, lamp, nx, ny, nz, corners));
                    for (int v = 0; v < 20; v += 5) {
                        builder.addVertex(corners[v], corners[v + 1], corners[v + 2]).setColor(-1).setUv(corners[v + 3], corners[v + 4])
                                .setUv1(bone, lamp).setLight(LightTexture.FULL_SKY).setNormal(nx, ny, nz);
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

    final Part fixed;
    final Part moving;
    private final int[] bone;
    private final int[] parent;
    /** The build step that raises each part. */
    private final int[] step;
    private final Matrix4f[] rest;
    private final float[] restTurn;
    private final Matrix4f[] world;
    private final FloatBuffer rows;
    private final Quads quads = new Quads();
    private final int[] first;
    @Nullable
    private VertexBuffer byPart;

    RocketMesh(int level) throws IOException {
        ResourceLocation model = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "rocket/level" + level + ".bin");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Minecraft.getInstance().getResourceManager().open(model)))) {
            if (in.readInt() != MAGIC) {
                throw new IOException(model + " is not a baked rocket");
            }
            int count = in.readShort();
            bone = new int[count];
            parent = new int[count];
            step = new int[count];
            rest = new Matrix4f[count];
            restTurn = new float[count * 3];
            world = new Matrix4f[count];
            for (int i = 0; i < count; i++) {
                String name = in.readUTF();
                // The first parts are what stands still, one per build step.
                bone[i] = i < ElevatorPhases.LAST ? -1 : RocketBone.byName(name).ordinal() * RocketPose.STRIDE;
                parent[i] = in.readShort();
                step[i] = in.readUnsignedByte();
                float[] m = new float[12];
                for (int k = 0; k < 12; k++) {
                    m[k] = in.readFloat();
                }
                rest[i] = new Matrix4f(m[0], m[4], m[8], 0, m[1], m[5], m[9], 0, m[2], m[6], m[10], 0, m[3], m[7], m[11], 1);
                for (int k = 0; k < 3; k++) {
                    restTurn[i * 3 + k] = in.readFloat();
                }
                world[i] = new Matrix4f();
            }
            rows = MemoryUtil.memAllocFloat(count * 12);
            fixed = new Part(in, quads);
            moving = new Part(in, quads);
        }
        first = new int[bone.length + 1];
        quads.sort(Comparator.comparingInt(Quad::bone));
        for (Quad quad : quads) {
            first[quad.bone() + 1]++;
        }
        for (int i = 0; i < bone.length; i++) {
            first[i + 1] += first[i];
        }
    }

    /** The same quads part after part, as the game's own shaders want them; built only when a shader pack asks. */
    VertexBuffer byPart() {
        if (byPart == null) {
            byPart = new VertexBuffer(VertexBuffer.Usage.STATIC);
            try (ByteBufferBuilder memory = new ByteBufferBuilder(quads.size() * 4 * DefaultVertexFormat.NEW_ENTITY.getVertexSize())) {
                BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                for (Quad q : quads) {
                    for (int v = 0; v < 20; v += 5) {
                        builder.addVertex(q.corners[v], q.corners[v + 1], q.corners[v + 2]).setColor(-1).setUv(q.corners[v + 3], q.corners[v + 4])
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(q.lamp > 0 ? LightTexture.FULL_BRIGHT : LightTexture.FULL_SKY).setNormal(q.nx, q.ny, q.nz);
                    }
                }
                byPart.bind();
                byPart.upload(builder.buildOrThrow());
                VertexBuffer.unbind();
            }
        }
        return byPart;
    }

    int partFirst(int part) {
        return first[part];
    }

    int partQuads(int part) {
        return first[part + 1] - first[part];
    }

    Matrix4f world(int part) {
        return world[part];
    }

    int matrices() {
        return bone.length;
    }

    /** {@code sunk}: how far under its place the last step built still is, in blocks. A hidden part gets a matrix of zeros: its faces have no size, so the card drops them. */
    void pose(RocketPose pose, int phase, float sunk) {
        float[] p = pose.bones;
        for (int i = 0; i < bone.length; i++) {
            Matrix4f m = world[i];
            if (step[i] > phase) {
                m.zero();
            } else if (bone[i] < 0) {
                m.identity();
            } else if (p[bone[i] + RocketPose.SHOWN] == 0) {
                m.zero();
            } else {
                int b = bone[i];
                (parent[i] < 0 ? m.identity() : m.set(world[parent[i]])).mul(rest[i])
                        .translate(p[b] / 16, p[b + 1] / 16, p[b + 2] / 16)
                        .rotateZYX((restTurn[i * 3 + 2] + p[b + RocketPose.TURN_Z]) * RAD, (restTurn[i * 3 + 1] + p[b + RocketPose.TURN_Y]) * RAD,
                                (restTurn[i * 3] + p[b + RocketPose.TURN_X]) * RAD);
                float height = p[b + RocketPose.HEIGHT];
                if (height != 1) {
                    m.scale(1, height, 1);
                }
            }
            float down = step[i] == phase ? sunk : 0;
            int at = i * 12;
            rows.put(at, m.m00()).put(at + 1, m.m10()).put(at + 2, m.m20()).put(at + 3, m.m30())
                    .put(at + 4, m.m01()).put(at + 5, m.m11()).put(at + 6, m.m21()).put(at + 7, m.m31() - down)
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
