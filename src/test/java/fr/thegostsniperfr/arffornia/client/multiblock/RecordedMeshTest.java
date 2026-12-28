package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.RenderType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecordedMeshTest {
    private static final int VERTICES = 200;
    /** Every real one needs the game's registries; the mesh only uses it as a key. */
    private static final RenderType LAYER = null;

    @Test
    void aReplayWritesWhatTheRendererWouldHaveWrittenAtThatPose() {
        PoseStack pose = new PoseStack();
        pose.translate(3, -2, 7);
        pose.mulPose(Axis.YP.rotationDegrees(90));
        Written direct = new Written();
        draw(pose.last(), direct);

        RecordedMesh mesh = new RecordedMesh();
        draw(new PoseStack().last(), mesh.getBuffer(LAYER));
        Written replayed = new Written();
        mesh.replay(pose.last(), type -> replayed, false);

        assertEquals(direct.vertices, replayed.vertices);
    }

    @ParameterizedTest
    @CsvSource({"0, 1", "180, 0"})
    void aFaceIsLeftOutWhenItTurnsItsBackToTheCamera(float turn, int faces) {
        for (boolean isMirrored : new boolean[] {false, true}) {
            PoseStack pose = new PoseStack();
            pose.translate(0, 0, -10);
            pose.mulPose(Axis.YP.rotationDegrees(turn));
            RecordedMesh mesh = new RecordedMesh();
            faceTowardsZ(mesh.getBuffer(LAYER), isMirrored);
            Written replayed = new Written();

            mesh.replay(pose.last(), type -> replayed, true);

            assertEquals(faces * 4, replayed.vertices.size());
        }
    }

    @Test
    void aClearedMeshReplaysOnlyItsNextLook() {
        RecordedMesh mesh = new RecordedMesh();
        draw(new PoseStack().last(), mesh.getBuffer(LAYER));
        mesh.clear();
        faceTowardsZ(mesh.getBuffer(LAYER), false);
        Written replayed = new Written();

        mesh.replay(new PoseStack().last(), type -> replayed, false);

        assertEquals(4, replayed.vertices.size());
    }

    private static void faceTowardsZ(VertexConsumer buffer, boolean isMirrored) {
        float side = isMirrored ? -1 : 1;
        float[][] corners = {{-side, 1}, {-side, -1}, {side, -1}, {side, 1}};
        for (float[] corner : corners) {
            buffer.addVertex(corner[0], corner[1], 0, -1, 0, 0, 0, 0, 0, 0, 1);
        }
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer buffer) {
        for (int i = 0; i < VERTICES; i++) {
            buffer.addVertex(pose, i, i + 1, i + 2).setColor(0x80102030 + i).setUv(i / 256.0F, 0.5F).setOverlay(10 << 16 | 3).setLight(240 << 16 | i).setNormal(pose, 0, 0, 1);
        }
    }

    /** Each vertex as text, rounded: the two ways transform in a different order. */
    private static final class Written implements VertexConsumer {
        private final List<String> vertices = new ArrayList<>();

        private VertexConsumer add(String name, float... values) {
            StringBuilder text = new StringBuilder(vertices.removeLast()).append(' ').append(name);
            for (float value : values) {
                text.append(' ').append(Math.round(value * 1000));
            }
            vertices.add(text.toString());
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            vertices.add("");
            return add("at", x, y, z);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return add("colour", red, green, blue, alpha);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return add("uv", u, v);
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return add("overlay", u, v);
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return add("light", u, v);
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return add("normal", x, y, z);
        }
    }
}
