package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The {@code camera_path} action (spec 023 arrival): the view glides along a spline through the points for up to 10 s
 * over the plot, letterboxed, while the player stands still and the hand is hidden. The jump key ({@code Space}, shown) skips it; either way the client
 * reports {@code cinematic_done}, which only paces the tour.
 */
public final class TutorialCamera {
    /** The world under the path may still be meshing right after the plot paste: wait behind black, never longer. */
    private static final long MAX_WARMUP_NANOS = 2_500_000_000L;
    private static final long FADE_NANOS = 450_000_000L;

    @Nullable
    private static CameraPath path;
    private static List<Vec3> points = List.of();
    private static long warmupStartedAt;
    private static long startedAt;
    private static long durationNanos;
    @Nullable
    private static Entity eye;

    private TutorialCamera() {
    }

    public static boolean active() {
        return eye != null;
    }

    static void start(List<Vec3> pathPoints, @Nullable Vec3 lookAt, float seconds) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || pathPoints.size() < 2) {
            return;
        }
        points = List.copyOf(pathPoints);
        path = new CameraPath(points, lookAt);
        durationNanos = (long) (Mth.clamp(seconds, 1f, 10f) * 1_000_000_000L);
        warmupStartedAt = Util.getNanos();
        startedAt = 0;
        eye = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, mc.level);
        place(0);
        mc.setCameraEntity(eye);
    }

    /** Back to the player's own view; {@code report} tells the server the arrival is over. */
    static void stop(boolean report) {
        if (eye == null) {
            return;
        }
        eye = null;
        path = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setCameraEntity(mc.player);
        }
        if (report) {
            TutorialClient.report("cinematic_done", "");
        }
    }

    static void frame() {
        if (eye == null) {
            return;
        }
        long now = Util.getNanos();
        if (startedAt == 0) {
            if (!worldReady() && now - warmupStartedAt < MAX_WARMUP_NANOS) {
                place(0);
                return;
            }
            startedAt = now;
        }
        double t = (now - startedAt) / (double) durationNanos;
        if (t >= 1) {
            stop(true);
            return;
        }
        place(CameraPath.ease(t));
    }

    private static boolean worldReady() {
        Minecraft mc = Minecraft.getInstance();
        for (Vec3 point : points) {
            if (!mc.levelRenderer.isSectionCompiled(BlockPos.containing(point))) {
                return false;
            }
        }
        return mc.levelRenderer.hasRenderedAllSections();
    }

    private static void place(double u) {
        Vec3 at = path.at(u);
        float[] rotation = CameraPath.rotation(at, path.focus(u));
        eye.setPos(at);
        eye.xo = at.x;
        eye.yo = at.y;
        eye.zo = at.z;
        eye.setYRot(rotation[0]);
        eye.setXRot(rotation[1]);
        eye.yRotO = rotation[0];
        eye.xRotO = rotation[1];
    }

    /** 1 while waiting for the world, then fading to 0, so the first frame shown is already meshed. */
    private static float blackout() {
        if (startedAt == 0) {
            return 1;
        }
        return 1 - Mth.clamp((Util.getNanos() - startedAt) / (float) FADE_NANOS, 0, 1);
    }

    /** Letterbox bars and the skip key, over the world, while the HUD is hidden. */
    static void overlay(GuiGraphics g) {
        float black = blackout();
        if (black > 0) {
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (black * 255) << 24));
        }
        float t = startedAt == 0 ? 0 : Mth.clamp((Util.getNanos() - startedAt) / (float) durationNanos, 0, 1);
        float bars = TutorialPaint.easeOut(Math.min(t * 6, 1)) * g.guiHeight() * 0.11f;
        g.fill(0, 0, g.guiWidth(), (int) bars, 0xFF000000);
        g.fill(0, g.guiHeight() - (int) bars, g.guiWidth(), g.guiHeight(), 0xFF000000);
        g.fill(0, (int) bars - 1, (int) (g.guiWidth() * t), (int) bars, TutorialPaint.HOT);
        Component key = Minecraft.getInstance().options.keyJump.getTranslatedKeyMessage();
        Component label = Component.translatable("gui.arffornia.tutorial.camera.skip");
        float labelW = TutorialPaint.width(label, "ui", 8);
        float x = g.guiWidth() - 12 - labelW;
        float y = g.guiHeight() - bars / 2 - 4;
        TutorialPaint.text(g, label, "ui", 8, x, y, TutorialPaint.SOFT, TutorialPaint.Align.LEFT);
        TutorialPaint.keyCap(g, key, 7, x - 5, y + 0.5f, TutorialPaint.Align.RIGHT);
        if (TutorialClient.INSTANCE.step() != null) {
            TutorialPaint.text(g, TutorialClient.INSTANCE.objective(), "display", 11, 14, bars / 2 - 5, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        }
    }
}
