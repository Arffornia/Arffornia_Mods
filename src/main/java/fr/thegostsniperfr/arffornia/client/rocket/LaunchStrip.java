package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketTimeline;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Locale;

/**
 * The thin strip of a launch, top middle: one sentence that says what the rocket does and how long until the next thing, the
 * steps as a line, and the key of the camera. It slides in for the countdown and at each new step, then goes by itself.
 */
public final class LaunchStrip {
    /** As wide as its sentence with the key beside it, at most {@code WIDE}, or stacked where that would take over 30 % of the window or cut the sentence. */
    private static final int WIDE = 320, WIDE_H = 25, NARROW = 128, NARROW_H = 45, TOP = 4;
    /** A board's middle and half its width in blocks, and from how far it is read. */
    private static final double BOARD_Y = 3.1, BOARD_HALF = 1.6, BOARD_WITHIN = 24;
    private static final long SLIDE_MS = 260;
    private static final int IDLE_SEGMENT = 0xFF4A3A50;

    /** @param steps how many steps the flight has, {@code progress} how much of step {@code index} is over */
    private record Shown(Component said, int steps, int index, float progress, boolean isFollowed) {
    }

    private static float slide;
    private static long lastFrame;
    /** How far down the boss bars of this frame go, or 0. */
    private static int bossBars;
    @Nullable
    private static Shown pinned;

    private LaunchStrip() {
    }

    /** Pins a strip for screenshots, or none. */
    public static void showForTests(boolean isShown, boolean isFollowed) {
        pinned = !isShown ? null : new Shown(said(isFollowed ? "ascent" : "boosters", 252), 6, 2, 0.4F, isFollowed);
    }

    static void render(GuiGraphics g, @Nullable RocketView seen, boolean isFollowed) {
        Minecraft mc = Minecraft.getInstance();
        if (pinned != null) {
            draw(g, pinned, 1, 0);
            return;
        }
        int below = bossBars;
        bossBars = 0;
        boolean isAllowed = !mc.options.hideGui && (mc.screen == null || mc.screen instanceof ChatScreen) && !TutorialCamera.active();
        long now = Util.getMillis();
        float elapsed = Math.min(100, now - lastFrame) / (float) SLIDE_MS;
        lastFrame = now;
        if (seen == null || !isAllowed) {
            slide = 0;
            return;
        }
        RocketTimeline timeline = RocketTimeline.of(seen.timing);
        int current = timeline.index(seen.seconds);
        slide = Math.clamp(slide + (isFollowed || !hidesABoard(seen) ? elapsed : -elapsed), 0, 1);
        if (slide == 0) {
            return;
        }
        draw(g, new Shown(said(seen.seconds < 0 ? "loading" : timeline.steps().get(current).name(), secondsLeft(seen.timing, seen.seconds)),
                timeline.steps().size(), current, timeline.progress(current, seen.seconds), isFollowed), TutorialPaint.easeOut(slide), below);
    }

    /** Until the lift-off, then until the rocket stands on its pad again, then until the next one can leave. */
    static double secondsLeft(RocketMotion.Timing timing, double seconds) {
        return (seconds < timing.liftoff ? timing.liftoff : seconds < timing.seated() ? timing.seated() : timing.end) - seconds;
    }

    /** The player reads one of the quay's boards, high in the middle of the picture where the strip would be. */
    private static boolean hidesABoard(RocketView site) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        double top = Math.tan(Math.toRadians(mc.options.fov().get()) / 2), side = top * mc.getWindow().getWidth() / mc.getWindow().getHeight() * 0.3;
        for (int stand : site.level().stands()) {
            RocketSite.Stand at = RocketSite.STANDS.get(stand);
            Vector3f to = site.toWorld(at.x() / 16, BOARD_Y, at.z() / 16).subtract(camera.getPosition()).toVector3f();
            double ahead = to.dot(camera.getLookVector()), up = to.dot(camera.getUpVector()), across = Math.abs(to.dot(camera.getLeftVector()));
            if (ahead > 1 && ahead < BOARD_WITHIN && across < side * ahead + BOARD_HALF && up + BOARD_HALF > 0.7 * top * ahead && up - BOARD_HALF < top * ahead) {
                return true;
            }
        }
        return false;
    }

    /** A boss bar is drawn down to {@code bottom} in this frame: the strip goes below it. */
    static void clearOfBossBar(int bottom) {
        bossBars = Math.max(bossBars, bottom);
    }

    private static Component said(String step, double secondsLeft) {
        return Component.translatable("gui.arffornia.rocket.moment." + step, Component.translatable("gui.arffornia.rocket.clock", clock(secondsLeft)).withColor(BrandPaint.ACCENT & 0xFFFFFF));
    }

    /** {@code 1:11}, rounded up. */
    public static String clock(double seconds) {
        int left = (int) Math.ceil(Math.max(0, seconds));
        return String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60);
    }

    private static void draw(GuiGraphics g, Shown shown, float in, int below) {
        var window = Minecraft.getInstance().getWindow();
        int current = Math.max(1, (int) window.getGuiScale()), room = (int) (window.getWidth() * 0.3F);
        int wide = Math.min(current, room / WIDE), narrow = Math.clamp(room / NARROW, 1, Math.min(3, current));
        Component key = RocketCamera.KEY.getTranslatedKeyMessage();
        Component does = Component.translatable(shown.isFollowed() ? "gui.arffornia.rocket.camera.leave" : "gui.arffornia.rocket.camera.join");
        int keyW = BrandPaint.kbdWidth(key), doesW = (int) Math.ceil(ArfKit.width(does, ArfKit.Font.BODY, BrandPaint.SIZE));
        int beside = 8 + 10 + keyW + 4 + doesW + 8, said = (int) Math.ceil(ArfKit.width(shown.said(), ArfKit.Font.LABEL, BrandPaint.SIZE));
        // A readable strip on three short lines beats one line at scale 1.
        boolean isWide = said + beside <= WIDE && wide >= Math.min(2, current) && wide >= current - 1;
        int scale = isWide ? wide : narrow;
        int w = isWide ? said + beside : NARROW, h = isWide ? WIDE_H : NARROW_H;
        float fit = scale / (float) current;
        g.pose().pushPose();
        g.pose().scale(fit, fit, 1);
        FitScale.enter(fit);
        try {
            int x = Math.round(g.guiWidth() / fit - w) / 2, y = Math.round(-h + (h + TOP + below / fit) * in);
            BrandPaint.cutBox(g, x, y, w, h, 5, BrandPaint.HUD_GLASS);
            BrandPaint.cutEdge(g, x, y, w, h, 5, BrandPaint.EDGE);
            GuiLint.box(g, "panel", x, y, w, h, BrandPaint.EDGE, 0, "", false);
            int lineW = isWide ? w - beside : w - 12, lineX = x + (isWide ? 8 : 6);
            if (isWide) {
                ArfKit.text(g, ArfKit.fit(shown.said(), ArfKit.Font.LABEL, BrandPaint.SIZE, lineW), ArfKit.Font.LABEL, BrandPaint.SIZE, lineX, y + 5, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
                segments(g, lineX, y + 17, lineW, shown);
                int keyX = lineX + lineW + 10;
                BrandPaint.kbd(g, key, keyX, y + 6, BrandPaint.ACCENT);
                ArfKit.centredText(g, does, ArfKit.Font.BODY, BrandPaint.SIZE, keyX + keyW + 4, y + 6, 13, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            } else {
                ArfKit.lines(g, ArfKit.wrap(shown.said(), ArfKit.Font.LABEL, BrandPaint.SIZE, lineW, 2), BrandPaint.SIZE, 10, lineX, y + 4, BrandPaint.TEXT);
                segments(g, lineX, y + 25, lineW, shown);
                BrandPaint.kbd(g, key, x + w - 6 - keyW, y + h - 16, BrandPaint.ACCENT);
                ArfKit.centredText(g, does, ArfKit.Font.BODY, BrandPaint.SIZE, lineX, y + h - 16, 13, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            }
        } finally {
            FitScale.exit();
            g.pose().popPose();
        }
    }

    private static void segments(GuiGraphics g, float x, float y, float w, Shown shown) {
        float gap = 2, length = (w - gap * (shown.steps() - 1)) / shown.steps();
        for (int i = 0; i < shown.steps(); i++) {
            float from = x + i * (length + gap), done = i < shown.index() ? 1 : i == shown.index() ? shown.progress() : 0;
            ArfKit.chamfer(g, from, y, length, 3, 0, 0, 0, 0, IDLE_SEGMENT);
            if (done > 0) {
                BrandPaint.hGradient(g, from, y, length * done, 3, BrandPaint.GOLD, BrandPaint.ORANGE);
            }
        }
    }
}
