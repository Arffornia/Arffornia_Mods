package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The {@code camera_path} and {@code camera_tour} actions (spec 023, the opening film): the view glides along a
 * spline through each shot's points, letterboxed, while the player stands still and their hand, body and name are
 * hidden. A tour cuts through black between shots and captions each one. The jump key ({@code Space}, shown) skips
 * it; either way the client reports {@code cinematic_done}, so the others see the player's body again.
 */
public final class TutorialCamera {
    /** The world under the path may still be meshing right after the plot paste: wait behind black, never longer. */
    private static final long MAX_WARMUP_NANOS = 2_500_000_000L;
    private static final long FADE_NANOS = 450_000_000L;
    private static final long CUT_NANOS = 280_000_000L;
    private static final int EDGE = 14;
    private static final float SKIP_SIZE = 11;
    private static final int PROGRESS_WIDTH = 80;
    private static final float CAPTION_SIZE = 11;
    private static final int CAPTION_LINE = 14;
    private static final int CAPTION_PAD = 8;
    /** How long the line takes to go from the caption to what it names, and the outline to come up. */
    private static final long CALLOUT_NANOS = 500_000_000L;
    static final int CALLOUT_EDGE = 6;
    /** The game draws a text of a lower alpha as opaque. */
    private static final float MIN_TEXT_ALPHA = 0.05f;

    /** One glide: its spline, how long it lasts, the line shown under it, and the thing in the world that line names ({@link FilmCallout}). */
    public record Shot(List<Vec3> points, @Nullable Vec3 lookAt, float seconds, Component caption, @Nullable AABB target) {
        long nanos() {
            return (long) (seconds * 1_000_000_000L);
        }
    }

    private static List<Shot> shots = List.of();
    private static List<CameraPath> paths = List.of();
    private static long warmupStartedAt;
    private static long startedAt;
    private static long durationNanos;
    private static int shotIndex;
    private static long returnedAt;
    private static long returnReadyAt;
    @Nullable
    private static Entity eye;
    /** The view went to {@link #eye}; before that the world the film shows is still loading. */
    private static boolean attached;
    /** The skip key was seen released since the film began: a jump held from before does not skip it. */
    private static boolean skipReady;
    private static CameraType viewBefore = CameraType.FIRST_PERSON;

    private TutorialCamera() {
    }

    public static boolean active() {
        return eye != null;
    }

    /** The shot on screen, for the playthrough's per-shot camera metrics: a cut is not a jump. */
    public static int shotIndex() {
        return shotIndex;
    }

    /** The film is on screen: {@link #active} also covers the wait for its world, behind the loading screen or black. */
    public static boolean rolling() {
        return eye != null && startedAt != 0;
    }

    public static int shotCount() {
        return shots.size();
    }

    static void start(List<Vec3> pathPoints, @Nullable Vec3 lookAt, float seconds) {
        play(List.of(new Shot(pathPoints, lookAt, Mth.clamp(seconds, 1f, 10f), Component.empty(), null)));
    }

    static void play(List<Shot> tour) {
        Minecraft mc = Minecraft.getInstance();
        List<Shot> valid = tour.stream().filter(s -> s.points().size() >= 2).toList();
        if (mc.level == null || valid.isEmpty()) {
            return;
        }
        if (eye == null) {
            viewBefore = mc.options.getCameraType();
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
        warmupStartedAt = Util.getNanos();
        startedAt = 0;
        shotIndex = 0;
        eye = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, mc.level);
        attached = false;
        skipReady = false;
        place(0, 0);
    }

    /**
     * The game closes its loading screen once the ground under the player is drawn, and it only draws what the camera
     * looks at: the view leaves the player after that, never before.
     */
    private static boolean attach(Minecraft mc) {
        if (mc.screen instanceof ReceivingLevelScreen) {
            return false;
        }
        attached = true;
        warmupStartedAt = Util.getNanos();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(eye);
        if (mc.player != null) {
            // The game reads the keys into the body only while the view is the player's: a walk begun before would go on.
            mc.player.xxa = 0;
            mc.player.zza = 0;
            mc.player.setJumping(false);
        }
        return true;
    }

    /** The game took the view back (a respawn, another world): the film is over, or it would keep the HUD and the keys. */
    private static boolean lost(Minecraft mc) {
        return mc.level != eye.level() || attached && mc.getCameraEntity() != eye || mc.player != null && !mc.player.isAlive();
    }

    /** Once a tick: only the skip key, the chat and Esc answer during a film. */
    static void keys(Minecraft mc) {
        boolean pressed = false;
        for (KeyMapping key : mc.options.keyMappings) {
            if (key != mc.options.keyChat && key != mc.options.keyCommand) {
                while (key.consumeClick()) {
                    pressed |= key == mc.options.keyJump;
                }
            }
        }
        if (skipReady && pressed) {
            stop(true);
        }
        skipReady |= attached && !mc.options.keyJump.isDown();
    }

    /** Back to the player's own view; {@code done} (skipped or finished) tells the server. */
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
        mc.options.setCameraType(viewBefore);
        TutorialClient.INSTANCE.filmEnded();
        returnedAt = Util.getNanos();
        returnReadyAt = 0;
        if (done) {
            TutorialClient.report("cinematic_done", "");
        }
    }

    static void frame() {
        if (eye == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (lost(mc)) {
            stop(true);
            return;
        }
        if (!attached && !attach(mc)) {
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
        int bar = Math.round(g.guiHeight() * 0.11f);
        int bars = Math.round(bar * TutorialPaint.easeOut(Math.min(t * 6 * Math.max(1, durationNanos / 8_000_000_000f), 1)));
        if (black > 0) {
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (black * 255) << 24));
        }
        g.fill(0, 0, g.guiWidth(), bars, 0xFF000000);
        g.fill(0, g.guiHeight() - bars, g.guiWidth(), g.guiHeight(), 0xFF000000);
        float middle = g.guiHeight() - bar / 2f;
        Component skip = Component.empty().append(KeyText.key("key.jump")).append("  ").append(Component.translatable("gui.arffornia.tutorial.camera.skip"));
        TutorialPaint.text(g, skip, "ui", SKIP_SIZE, g.guiWidth() - EDGE, middle - SKIP_SIZE / 2, TutorialPaint.INK, TutorialPaint.Align.RIGHT);
        BrandPaint.bar(g, EDGE, middle - 1, PROGRESS_WIDTH, 3, t);
        if (TutorialClient.INSTANCE.step() != null) {
            TutorialPaint.text(g, TutorialClient.INSTANCE.step().title(), "display", 11, EDGE, bar / 2f - 5, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        }
        Component caption = startedAt == 0 ? Component.empty() : shots.get(shotIndex).caption();
        float shown = 1 - black / 0.6f;
        if (!caption.getString().isEmpty() && shown > MIN_TEXT_ALPHA) {
            int captionBottom = g.guiHeight() - bar - 8;
            int captionTop = captionTop(g, caption, captionBottom);
            AABB target = shots.get(shotIndex).target();
            if (target != null) {
                float drawn = TutorialPaint.easeOut(Mth.clamp((sinceCut() - CUT_NANOS) / (float) CALLOUT_NANOS, 0, 1));
                FilmCallout.draw(g, target, new FilmCallout.Area(CALLOUT_EDGE, bar + CALLOUT_EDGE, g.guiWidth() - CALLOUT_EDGE, captionTop - 2 * CALLOUT_EDGE),
                        g.guiWidth() / 2f, captionTop, drawn, Math.min(1, shown));
            }
            caption(g, caption, captionBottom, shown);
        }
    }

    private static long sinceCut() {
        long at = Util.getNanos() - startedAt;
        for (int i = 0; i < shotIndex; i++) {
            at -= shots.get(i).nanos();
        }
        return at;
    }

    private static List<FormattedText> captionLines(GuiGraphics g, Component caption) {
        return TutorialPaint.wrap(caption, "ui", CAPTION_SIZE, g.guiWidth() - 2 * (EDGE + CAPTION_PAD), 3);
    }

    private static int captionTop(GuiGraphics g, Component caption, int bottom) {
        return bottom - captionLines(g, caption).size() * CAPTION_LINE - 4;
    }

    /** On a dark plate, centred above the bottom bar (CIN-04, CIN-05); a small window breaks it into lines. */
    private static void caption(GuiGraphics g, Component caption, int bottom, float alpha) {
        List<FormattedText> lines = captionLines(g, caption);
        float w = Math.min(g.guiWidth() - 2 * (EDGE + CAPTION_PAD), TutorialPaint.width(caption, "ui", CAPTION_SIZE));
        float cx = g.guiWidth() / 2f;
        int top = captionTop(g, caption, bottom);
        int plate = ((int) (alpha * 0xC8) << 24) | 0x0E0A12;
        g.fill((int) (cx - w / 2 - CAPTION_PAD), top, (int) Math.ceil(cx + w / 2 + CAPTION_PAD), bottom, plate);
        int ink = ((int) (alpha * 255) << 24) | (TutorialPaint.INK & 0xFFFFFF);
        TutorialPaint.lines(g, lines, CAPTION_SIZE, CAPTION_LINE, cx, top + 2 + (CAPTION_LINE - CAPTION_SIZE) / 2, ink, TutorialPaint.Align.CENTER);
    }
}
