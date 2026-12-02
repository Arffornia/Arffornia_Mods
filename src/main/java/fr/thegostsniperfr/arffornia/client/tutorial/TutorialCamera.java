package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The {@code camera_path} action (spec 023 arrival): the view glides along the points for up to 10 s over the plot,
 * letterboxed, while the player stands still. The jump key ({@code Space}, shown) skips it; either way the client
 * reports {@code cinematic_done}, which only paces the tour.
 */
public final class TutorialCamera {
    private static final float PITCH = 28f;

    private static List<Vec3> points = List.of();
    private static long startedAt;
    private static long durationMs;
    @Nullable
    private static Entity eye;

    private TutorialCamera() {
    }

    public static boolean active() {
        return eye != null;
    }

    static void start(List<Vec3> path, float seconds) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || path.size() < 2) {
            return;
        }
        points = List.copyOf(path);
        durationMs = (long) (Mth.clamp(seconds, 1f, 10f) * 1000);
        startedAt = Util.getMillis();
        eye = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, mc.level);
        place(0);
        eye.setOldPosAndRot();
        mc.setCameraEntity(eye);
    }

    /** Back to the player's own view; {@code report} tells the server the arrival is over. */
    static void stop(boolean report) {
        if (eye == null) {
            return;
        }
        eye = null;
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
        float t = (Util.getMillis() - startedAt) / (float) durationMs;
        if (t >= 1) {
            stop(true);
            return;
        }
        place(t);
    }

    private static void place(float t) {
        float eased = t * t * (3 - 2 * t);
        float scaled = eased * (points.size() - 1);
        int i = Math.min(points.size() - 2, (int) scaled);
        float k = scaled - i;
        Vec3 a = points.get(i);
        Vec3 b = points.get(i + 1);
        Vec3 at = a.lerp(b, k);
        Vec3 dir = b.subtract(a);
        float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        eye.setPos(at);
        eye.xo = at.x;
        eye.yo = at.y;
        eye.zo = at.z;
        eye.setYRot(yaw);
        eye.setXRot(PITCH);
        eye.yRotO = yaw;
        eye.xRotO = PITCH;
    }

    /** Letterbox bars and the skip key, over the world, while the HUD is hidden. */
    static void overlay(GuiGraphics g) {
        float t = Mth.clamp((Util.getMillis() - startedAt) / (float) durationMs, 0, 1);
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
