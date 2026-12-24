package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketTimeline;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The thin strip of a launch, top middle: the step, how long until lift-off, until the rocket is back or until it is ready again, the
 * steps as a line, and the key of the camera. It slides in for the countdown and at each new step, then goes by itself.
 */
public final class LaunchStrip {
    /** One line with the key beside it, or stacked, in a window where one line would take over 30 % of the width. */
    private static final int WIDE = 288, WIDE_H = 25, NARROW = 128, NARROW_H = 45, TOP = 4;
    private static final long SHOWN_MS = 8000, SLIDE_MS = 260;
    private static final int IDLE_SEGMENT = 0xFF4A3A50;

    /** @param steps how many steps the flight has, {@code progress} how much of step {@code index} is over */
    private record Shown(Component name, Component clock, int steps, int index, float progress, boolean isFollowed) {
    }

    @Nullable
    private static RocketView flight;
    private static int step;
    private static long shownAt = -SHOWN_MS;
    private static float slide;
    private static long lastFrame;
    /** How far down the boss bars of this frame go, or 0. */
    private static int bossBars;
    @Nullable
    private static Shown pinned;

    private LaunchStrip() {
    }

    /** Shows the strip again: the player just used its key. */
    static void call() {
        shownAt = Util.getMillis();
    }

    /** Pins a strip for screenshots, or none. */
    public static void showForTests(boolean isShown, boolean isFollowed) {
        pinned = !isShown ? null : new Shown(name("boosters"), Component.translatable("gui.arffornia.rocket.back_in", clock(252)), 6, 2, 0.4F, isFollowed);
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
        if (seen == null) {
            flight = null;
        }
        if (seen == null || !isAllowed) {
            slide = 0;
            return;
        }
        RocketTimeline timeline = RocketTimeline.of(seen.timing);
        int current = timeline.index(seen.seconds);
        if (seen != flight || current != step) {
            flight = seen;
            step = current;
            shownAt = now;
        }
        boolean isWanted = seen.seconds < seen.timing.liftoff || now - shownAt < SHOWN_MS;
        slide = Math.clamp(slide + (isWanted ? elapsed : -elapsed), 0, 1);
        if (slide == 0) {
            return;
        }
        Countdown countdown = countdown(seen.timing, seen.seconds, seen.next);
        draw(g, new Shown(name(seen.seconds < 0 ? "loading" : timeline.steps().get(current).name()),
                Component.translatable("gui.arffornia.rocket." + countdown.to(), clock(countdown.seconds())),
                timeline.steps().size(), current, timeline.progress(current, seen.seconds), isFollowed), TutorialPaint.easeOut(slide), below);
    }

    /** What the strip counts down to, {@code liftoff_in}, {@code back_in} or {@code ready_in}, and how long it takes. */
    record Countdown(String to, double seconds) {
    }

    /** @param next the flight that waits for this one: the rocket is then loaded and leaves again without being ready in between */
    static Countdown countdown(RocketMotion.Timing timing, double seconds, @Nullable RocketMotion.Timing next) {
        if (seconds < timing.liftoff) {
            return new Countdown("liftoff_in", timing.liftoff - seconds);
        }
        if (seconds < timing.seated()) {
            return new Countdown("back_in", timing.seated() - seconds);
        }
        return next == null ? new Countdown("ready_in", timing.end - seconds) : new Countdown("liftoff_in", timing.end - seconds + RocketMotion.LOADING + next.liftoff);
    }

    /** A boss bar is drawn down to {@code bottom} in this frame: the strip goes below it. */
    static void clearOfBossBar(int bottom) {
        bossBars = Math.max(bossBars, bottom);
    }

    private static Component name(String step) {
        return Component.translatable("gui.arffornia.rocket.moment." + step);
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
        // A readable strip on three short lines beats one line at scale 1.
        boolean isWide = wide >= Math.min(2, current) && wide >= current - 1;
        int scale = isWide ? wide : narrow;
        int w = isWide ? WIDE : NARROW, h = isWide ? WIDE_H : NARROW_H;
        float fit = scale / (float) current;
        g.pose().pushPose();
        g.pose().scale(fit, fit, 1);
        FitScale.enter(fit);
        try {
            int x = Math.round(g.guiWidth() / fit - w) / 2, y = Math.round(-h + (h + TOP + below / fit) * in);
            BrandPaint.cutBox(g, x, y, w, h, 5, BrandPaint.HUD_GLASS);
            BrandPaint.cutEdge(g, x, y, w, h, 5, BrandPaint.EDGE);
            GuiLint.box(g, "panel", x, y, w, h, BrandPaint.EDGE, 0, "", false);
            Component key = RocketCamera.KEY.getTranslatedKeyMessage();
            Component does = Component.translatable(shown.isFollowed() ? "gui.arffornia.rocket.camera.leave" : "gui.arffornia.rocket.camera.join");
            int keyW = BrandPaint.kbdWidth(key), doesW = (int) Math.ceil(ArfKit.width(does, ArfKit.Font.BODY, BrandPaint.SIZE));
            int lineW = isWide ? w - 8 - 10 - keyW - 4 - doesW - 8 : w - 12, lineX = x + (isWide ? 8 : 6);
            float clockW = ArfKit.width(shown.clock(), ArfKit.Font.LABEL, BrandPaint.SIZE);
            if (isWide) {
                ArfKit.text(g, ArfKit.fit(shown.name(), ArfKit.Font.DISPLAY, BrandPaint.SIZE, lineW - clockW - 6), ArfKit.Font.DISPLAY, BrandPaint.SIZE, lineX, y + 5,
                        BrandPaint.TEXT, TutorialPaint.Align.LEFT);
                ArfKit.text(g, shown.clock(), ArfKit.Font.LABEL, BrandPaint.SIZE, lineX + lineW, y + 5, BrandPaint.ACCENT, TutorialPaint.Align.RIGHT);
                segments(g, lineX, y + 17, lineW, shown);
                int keyX = lineX + lineW + 10;
                BrandPaint.kbd(g, key, keyX, y + 6, BrandPaint.ACCENT);
                ArfKit.centredText(g, does, ArfKit.Font.BODY, BrandPaint.SIZE, keyX + keyW + 4, y + 6, 13, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            } else {
                ArfKit.text(g, ArfKit.fit(shown.name(), ArfKit.Font.DISPLAY, BrandPaint.SIZE, lineW), ArfKit.Font.DISPLAY, BrandPaint.SIZE, lineX, y + 4, BrandPaint.TEXT,
                        TutorialPaint.Align.LEFT);
                ArfKit.text(g, shown.clock(), ArfKit.Font.LABEL, BrandPaint.SIZE, lineX, y + 14, BrandPaint.ACCENT, TutorialPaint.Align.LEFT);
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
