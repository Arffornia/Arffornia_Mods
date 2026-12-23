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

import java.util.ArrayList;
import java.util.List;

/**
 * The {@code camera_path} and {@code camera_tour} actions (spec 023 arrival and preview): the view glides along a
 * spline through each shot's points, letterboxed, while the player stands still and their hand, body and name are
 * hidden. A tour cuts through black between shots and captions each one. The jump key ({@code Space}, shown) skips
 * it; either way the client reports {@code cinematic_done}, which only paces the tour, unless it is a replay.
 */
public final class TutorialCamera {
    /** The world under the path may still be meshing right after the plot paste: wait behind black, never longer. */
    private static final long MAX_WARMUP_NANOS = 2_500_000_000L;
    private static final long FADE_NANOS = 450_000_000L;
    private static final long CUT_NANOS = 280_000_000L;

    /** One glide: its spline, how long it lasts, and the line shown under it. */
    public record Shot(List<Vec3> points, @Nullable Vec3 lookAt, float seconds, Component caption) {
        long nanos() {
            return (long) (seconds * 1_000_000_000L);
        }
    }

    private static List<Shot> shots = List.of();
    private static List<CameraPath> paths = List.of();
    private static boolean report;
    private static long warmupStartedAt;
    private static long startedAt;
    private static long durationNanos;
    private static int shotIndex;
    private static long returnedAt;
    private static long returnReadyAt;
    @Nullable
    private static Entity eye;

    private TutorialCamera() {
    }

    public static boolean active() {
        return eye != null;
    }

    /** The shot on screen, for the playthrough's per-shot camera metrics: a cut is not a jump. */
    public static int shotIndex() {
        return shotIndex;
    }

    static void start(List<Vec3> pathPoints, @Nullable Vec3 lookAt, float seconds) {
        play(List.of(new Shot(pathPoints, lookAt, Mth.clamp(seconds, 1f, 10f), Component.empty())), true);
    }

    static void play(List<Shot> tour, boolean reportDone) {
        Minecraft mc = Minecraft.getInstance();
        List<Shot> valid = tour.stream().filter(s -> s.points().size() >= 2).toList();
        if (mc.level == null || valid.isEmpty()) {
            return;
        }
        shots = valid;
        List<CameraPath> built = new ArrayList<>();
        long total = 0;
        for (Shot shot : valid) {
            built.add(new CameraPath(shot.points(), shot.lookAt()));
            total += shot.nanos();
        }
        paths = built;
        durationNanos = total;
        report = reportDone;
        warmupStartedAt = Util.getNanos();
        startedAt = 0;
        shotIndex = 0;
        eye = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, mc.level);
        place(0, 0);
        mc.setCameraEntity(eye);
    }

    /** Back to the player's own view; {@code done} (skipped or finished) tells the server, unless this is a replay. */
    static void stop(boolean done) {
        if (eye == null) {
            returnedAt = 0;
            return;
        }
        eye = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setCameraEntity(mc.player);
        }
        returnedAt = Util.getNanos();
        returnReadyAt = 0;
        if (done && report) {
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
                place(0, 0);
                return;
            }
            startedAt = now;
        }
        long elapsed = now - startedAt;
        if (elapsed >= durationNanos) {
            stop(true);
            return;
        }
        int index = 0;
        long shotStart = 0;
        while (index < shots.size() - 1 && elapsed >= shotStart + shots.get(index).nanos()) {
            shotStart += shots.get(index).nanos();
            index++;
        }
        shotIndex = index;
        place(index, CameraPath.ease((elapsed - shotStart) / (double) shots.get(index).nanos()));
    }

    private static boolean worldReady() {
        Minecraft mc = Minecraft.getInstance();
        for (Shot shot : shots) {
            for (Vec3 point : shot.points()) {
                if (!mc.levelRenderer.isSectionCompiled(BlockPos.containing(point))) {
                    return false;
                }
            }
        }
        return mc.levelRenderer.hasRenderedAllSections();
    }

    private static void place(int index, double u) {
        CameraPath path = paths.get(index);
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

    /**
     * How black the frame is: 1 while waiting for the world, then fading in, and a dip through black at each cut so a
     * new shot never pops in.
     */
    private static float blackout() {
        if (startedAt == 0) {
            return 1;
        }
        long elapsed = Util.getNanos() - startedAt;
        float black = 1 - Mth.clamp(elapsed / (float) FADE_NANOS, 0, 1);
        long boundary = 0;
        for (int i = 0; i < shots.size() - 1; i++) {
            boundary += shots.get(i).nanos();
            long distance = Math.abs(elapsed - boundary);
            if (distance < CUT_NANOS) {
                black = Math.max(black, 1 - distance / (float) CUT_NANOS);
            }
        }
        return black;
    }

    /** Leaving the server: no camera, and no black fade waiting for the next world. */
    static void reset() {
        stop(false);
        returnedAt = 0;
    }

    /** True while the view back at the player is still behind black or fading in. */
    public static boolean returning() {
        return returnedAt != 0;
    }

    /**
     * Back at the player, the sections around them were culled while the camera was away: until they are meshed again
     * the player would see the void under their feet for a frame, so the view stays black, then fades in.
     */
    static void returnOverlay(GuiGraphics g) {
        if (returnedAt == 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getNanos();
        if (returnReadyAt == 0) {
            boolean meshed = mc.player != null && mc.levelRenderer.isSectionCompiled(mc.player.blockPosition().below())
                    && mc.levelRenderer.hasRenderedAllSections();
            if (meshed || now - returnedAt > MAX_WARMUP_NANOS) {
                returnReadyAt = now;
            }
        }
        float black = returnReadyAt == 0 ? 1 : 1 - Mth.clamp((now - returnReadyAt) / (float) FADE_NANOS, 0, 1);
        if (black <= 0) {
            returnedAt = 0;
            return;
        }
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (black * 255) << 24));
    }

    /** Letterbox bars, the caption and the skip key, over the world, while the HUD is hidden. */
    static void overlay(GuiGraphics g) {
        float black = blackout();
        float t = startedAt == 0 ? 0 : Mth.clamp((Util.getNanos() - startedAt) / (float) durationNanos, 0, 1);
        float bars = TutorialPaint.easeOut(Math.min(t * 6 * Math.max(1, durationNanos / 8_000_000_000f), 1)) * g.guiHeight() * 0.11f;
        if (black > 0) {
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (black * 255) << 24));
        }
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
            TutorialPaint.text(g, TutorialClient.INSTANCE.step().title(), "display", 11, 14, bars / 2 - 5, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        }
        Component caption = shots.isEmpty() || startedAt == 0 ? Component.empty() : shots.get(Math.min(shotIndex, shots.size() - 1)).caption();
        if (!caption.getString().isEmpty() && black < 0.6f) {
            caption(g, caption, g.guiHeight() - bars - 8, 1 - black / 0.6f);
        }
    }

    /** One line on a dark plate, centred above the bottom bar (CIN-04, CIN-05). */
    private static void caption(GuiGraphics g, Component caption, float bottom, float alpha) {
        float size = 11;
        float w = TutorialPaint.width(caption, "ui", size);
        float cx = g.guiWidth() / 2f;
        int padX = 8;
        int h = 18;
        int top = (int) bottom - h;
        int plate = ((int) (alpha * 0xC8) << 24) | 0x0E0A12;
        g.fill((int) (cx - w / 2 - padX), top, (int) Math.ceil(cx + w / 2 + padX), (int) bottom, plate);
        int ink = ((int) (alpha * 255) << 24) | (TutorialPaint.INK & 0xFFFFFF);
        TutorialPaint.text(g, caption, "ui", size, cx, top + (h - size) / 2f, ink, TutorialPaint.Align.CENTER);
    }
}
