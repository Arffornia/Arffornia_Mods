package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The vertices a renderer wrote, kept to be written again without working them out. It goes through the same buffers
 * and render types as the first time, so shader packs and Sodium see an ordinary block entity.
 */
final class RecordedMesh implements MultiBufferSource {
    private final Map<RenderType, Vertices> layers = new LinkedHashMap<>();

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return layers.computeIfAbsent(type, key -> new Vertices());
    }

    /** Keeps the room of the last look for the next one. */
    void clear() {
        layers.values().forEach(vertices -> vertices.count = 0);
    }

    /** With {@code isFacingOnly}, leaves out the quads turned away from the camera, which stands at the origin of {@code pose}'s target. */
    void replay(PoseStack.Pose pose, MultiBufferSource buffers, boolean isFacingOnly) {
        Vector3f camera = isFacingOnly ? new Matrix4f(pose.pose()).invert().transformPosition(new Vector3f()) : null;
        layers.forEach((type, vertices) -> {
            if (vertices.count > 0) {
                vertices.replay(pose, buffers.getBuffer(type), type == null || type.mode() == VertexFormat.Mode.QUADS ? camera : null);
            }
        });
    }

    private static final class Vertices implements VertexConsumer {
        private static final int X = 0, Y = 1, Z = 2, COLOUR = 3, U = 4, V = 5, OVERLAY = 6, LIGHT = 7, NORMAL_X = 8, NORMAL_Y = 9, NORMAL_Z = 10;
        private static final int STRIDE = 11;

        private int[] data = new int[STRIDE * 64];
        private int count;

        private void set(int element, int value) {
            data[(count - 1) * STRIDE + element] = value;
        }

        private void set(int element, float value) {
            set(element, Float.floatToRawIntBits(value));
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (++count * STRIDE > data.length) {
                data = Arrays.copyOf(data, data.length * 2);
            }
            set(X, x);
            set(Y, y);
            set(Z, z);
            set(COLOUR, -1);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            set(COLOUR, FastColor.ARGB32.color(alpha, red, green, blue));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            set(U, u);
            set(V, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            set(OVERLAY, u & 0xFFFF | v << 16);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            set(LIGHT, u & 0xFFFF | v << 16);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            set(NORMAL_X, x);
            set(NORMAL_Y, y);
            set(NORMAL_Z, z);
            return this;
        }

        private float at(int index) {
            return Float.intBitsToFloat(data[index]);
        }

        /** The normal of the quad's own corners: a block model only keeps the nearest of six sides. A mirrored machine winds its corners backwards. */
        private boolean isTurnedAway(int quad, Vector3f camera) {
            float x = at(quad + X), y = at(quad + Y), z = at(quad + Z);
            int next = quad + STRIDE, last = quad + 3 * STRIDE;
            float ax = at(next + X) - x, ay = at(next + Y) - y, az = at(next + Z) - z;
            float bx = at(last + X) - x, by = at(last + Y) - y, bz = at(last + Z) - z;
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
            float outward = nx * at(quad + NORMAL_X) + ny * at(quad + NORMAL_Y) + nz * at(quad + NORMAL_Z);
            float towards = nx * (camera.x - x) + ny * (camera.y - y) + nz * (camera.z - z);
            return outward * towards < 0;
        }

        private void replay(PoseStack.Pose pose, VertexConsumer buffer, @Nullable Vector3f camera) {
            Vector3f position = new Vector3f();
            Vector3f normal = new Vector3f();
            for (int i = 0; i < count * STRIDE; i += STRIDE) {
                if (camera != null && i % (4 * STRIDE) == 0 && isTurnedAway(i, camera)) {
                    i += 3 * STRIDE;
                    continue;
                }
                pose.pose().transformPosition(at(i + X), at(i + Y), at(i + Z), position);
                pose.transformNormal(at(i + NORMAL_X), at(i + NORMAL_Y), at(i + NORMAL_Z), normal);
                buffer.addVertex(position.x, position.y, position.z, data[i + COLOUR], at(i + U), at(i + V), data[i + OVERLAY], data[i + LIGHT],
                        normal.x, normal.y, normal.z);
            }
        }
    }
}
