package fr.thegostsniperfr.arffornia.client.accelerator;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.BeamView;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.GuideView;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.RunState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The client cost of the accelerator FX (spec 022 performance budget, "the profile covers 5 rings"): five rings at the
 * 64-pylon cap with 12 detectors each, all colliding with every flash, arc and event display showing, drawn into a
 * counting buffer. Prints the CPU time per frame and the quads sent to the GPU.
 */
class BeamFxCostTest {
    private static final int PYLONS = 64;
    private static final int DETECTORS = 12;
    private static final int RINGS = 5;
    private static final float COLLISION_PEAK = 3;
    private static final BlockPos CAMERA = new BlockPos(0, 88, 0);

    /** A 64-pylon ring of 20-block segments around {@code centre} (about 400 blocks, 128 across), detectors on every fifth segment. */
    private static BeamFx.Ring ring(BlockPos centre) {
        List<BlockPos> nodes = new ArrayList<>();
        for (int i = 0; i <= PYLONS; i++) {
            double angle = Math.PI * 2 * i / (PYLONS + 1);
            nodes.add(centre.offset((int) Math.round(Math.cos(angle) * 63), 0, (int) Math.round(Math.sin(angle) * 63)));
        }
        List<GuideView> guides = new ArrayList<>();
        List<BlockPos> detectors = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            BlockPos from = nodes.get(i);
            BlockPos to = nodes.get((i + 1) % nodes.size());
            guides.add(new GuideView(from, to, true));
            if (i % 5 == 2 && detectors.size() < DETECTORS) {
                detectors.add(new BlockPos((from.getX() + to.getX()) / 2, from.getY(), (from.getZ() + to.getZ()) / 2));
            }
        }
        return BeamFx.ring(guides, detectors, nodes.getFirst());
    }

    private static BeamView colliding(BeamFx.Ring ring) {
        return new BeamView(RunState.COLLIDING, 0, ResourceLocation.fromNamespaceAndPath("arffornia", "void_analyser"), 1, 0,
                List.of(), null, null, false);
    }

    private static final class CountingBuffer implements VertexConsumer {
        private long vertices;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            vertices++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    /** One frame of every ring, the way {@code InjectorRenderer} draws it, from a camera over the rings' middle. */
    private static long frame(List<BeamFx.Ring> rings, CountingBuffer buffer, float now) {
        Matrix4f matrix = new Matrix4f();
        long quads = 0;
        for (BeamFx.Ring ring : rings) {
            BeamView view = colliding(ring);
            BlockPos origin = ring.origin();
            float camX = CAMERA.getX() - origin.getX();
            float camY = CAMERA.getY() - origin.getY();
            float camZ = CAMERA.getZ() - origin.getZ();
            BeamBrush soot = new BeamBrush(buffer, matrix, camX, camY, camZ);
            BeamFx.backdrops(soot, ring, view, now, null);
            BeamBrush glow = new BeamBrush(buffer, matrix, camX, camY, camZ);
            BeamFx.glow(glow, ring, view, now, 1, null);
            BeamBrush dark = new BeamBrush(buffer, matrix, camX, camY, camZ);
            BeamFx.soot(dark, ring, view, now);
            quads += soot.quads() + glow.quads() + dark.quads();
        }
        return quads;
    }

    @Test
    void fiveFullRingsCollidingAtOnceDrawUnderTwoMillisecondsOfCpuPerFrame() {
        // Arrange: the rings stacked over one another, so every detector's FX is close enough to draw: the worst case.
        List<BeamFx.Ring> rings = new ArrayList<>();
        for (int r = 0; r < RINGS; r++) {
            rings.add(ring(new BlockPos(0, 64 + r * 6, 0)));
        }
        CountingBuffer buffer = new CountingBuffer();
        float now = 2 * 20 + COLLISION_PEAK;
        for (int warm = 0; warm < 300; warm++) {
            frame(rings, buffer, now + warm % 2 * 0.5F);
        }

        // Act
        int frames = 500;
        long quads = 0;
        long started = System.nanoTime();
        for (int f = 0; f < frames; f++) {
            quads = frame(rings, buffer, now + f % 2 * 0.5F);
        }
        double micros = (System.nanoTime() - started) / 1_000.0 / frames;
        System.out.printf("Accelerator FX cost: %d rings x %d pylons x %d detectors colliding: %.0f us CPU and %d quads per frame%n",
                RINGS, PYLONS, DETECTORS, micros, quads);

        // Assert
        assertEquals(RINGS * DETECTORS, rings.stream().mapToInt(BeamFx.Ring::detectorCount).sum(), "fixture: 12 detectors per ring");
        assertTrue(quads < 200_000, "Five full rings should stay under 200k quads per frame, drew " + quads);
        assertTrue(micros < 2_000, "Five full rings should cost under 2 ms of CPU per frame, took " + micros + " us");
    }
}
