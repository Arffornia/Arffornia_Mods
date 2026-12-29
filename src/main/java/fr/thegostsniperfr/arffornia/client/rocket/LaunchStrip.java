package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketTelemetry;
import fr.thegostsniperfr.arffornia.rocket.RocketTimeline;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

/**
 * The thin strip of a launch, top middle: one sentence that says what the rocket does and how long until the next thing, the
 * steps as a line, how high and how fast the rocket flies, what to do next once it comes back, and the key of the camera. It slides in for the countdown and slides away while the rocket or a board of the quay would be behind it.
 */
public final class LaunchStrip {
    /** As wide as its sentence with the key beside it, at most {@code WIDE}, or stacked where that would take over 30 % of the window or cut the sentence. */
    private static final int WIDE = 320, WIDE_H = 25, NARROW = 128, NARROW_H = 45, ROW_H = 11, TOP = 4;
    /** A board's middle and half its width in blocks, and from how far it is read. */
    private static final double BOARD_Y = 3.1, BOARD_HALF = 1.6, BOARD_WITHIN = 24;
    private static final long SLIDE_MS = 260;
    /** It stays away this long after what it hid has moved on, so that a turn of the head does not make it come and go. */
    private static final long AWAY_MS = 1200;
    /** Half the hull's width in blocks, and in how many places along the hull it is looked for. */
    private static final double HULL_HALF = 2.75;
    private static final int HULL_POINTS = 12;
    /** The steps whose sentence says what flies. */
    private static final Set<String> NAMES_CARGO = Set.of("loading", "countdown", "ascent");
    private static final Component NEXT_MODULE = Component.translatable("gui.arffornia.rocket.next.module");
    private static final int IDLE_SEGMENT = 0xFF4A3A50;

    /** How much of the window's height the strip took when last drawn. */
    private static float covered = 0.2F;

    /** @param steps how many steps the flight has, {@code progress} how much of step {@code index} is over, {@code flight} null while the rocket is not in the air, {@code next} what the player does after the flight, or null */
    private record Shown(Component said, int steps, int index, float progress, @Nullable RocketTelemetry flight, @Nullable Component next, boolean isFollowed) {
    }

    private static float slide;
    private static long lastFrame;
    private static long awayUntil;
    /** How far down the boss bars of this frame go, or 0. */
    private static int bossBars;
    @Nullable
    private static Shown pinned;

    private LaunchStrip() {
    }

    /** Pins a strip for screenshots, or none. */
    public static void showForTests(boolean isShown, boolean isFollowed) {
        pinned = !isShown ? null : new Shown(said(isFollowed ? "ascent" : "boosters", 252), 6, 2, 0.4F, new RocketTelemetry(180, 18_260), null, isFollowed);
    }

    /** Pins the strip of the guided view that says to deliver the module, in the air or on the pad. */
    public static void showNextForTests(boolean isLanded) {
        pinned = new Shown(said(isLanded ? "refuel" : "ship", 72), 6, isLanded ? 5 : 3, 0.4F, isLanded ? null : new RocketTelemetry(180, 18_260), NEXT_MODULE, true);
    }

    /** The goal line is not on screen in the guided view, so the strip says it, but only once the take-off is over. */
    static boolean saysModule(RocketTimeline timeline, double seconds, boolean isFollowed, BooleanSupplier asksForModule) {
        return isFollowed && timeline.isReturning(seconds) && asksForModule.getAsBoolean();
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
        if (hidesABoard(seen) || hidesTheRocket(seen)) {
            awayUntil = now + AWAY_MS;
        }
        slide = Math.clamp(slide + (isFollowed || now >= awayUntil ? elapsed : -elapsed), 0, 1);
        if (slide == 0) {
            return;
        }
        String step = seen.seconds < 0 ? "loading" : timeline.steps().get(current).name();
        draw(g, new Shown(said(seen.carriesModule && NAMES_CARGO.contains(step) ? step + ".module" : step, secondsLeft(seen.timing, seen.seconds)),
                timeline.steps().size(), current, timeline.progress(current, seen.seconds),
                RocketTelemetry.isFlying(seen.timing, seen.seconds) ? RocketTelemetry.at(seen.timing, seen.seconds) : null,
                saysModule(timeline, seen.seconds, isFollowed, TutorialHud::asksForModule) ? NEXT_MODULE : null, isFollowed), TutorialPaint.easeOut(slide), below);
    }

    /** Until the lift-off, then until the rocket stands on its pad again, then until the next one can leave. */
    static double secondsLeft(RocketMotion.Timing timing, double seconds) {
        return (seconds < timing.liftoff ? timing.liftoff : seconds < timing.seated() ? timing.seated() : timing.end) - seconds;
    }

    /** The player reads one of the quay's boards, high in the middle of the picture where the strip would be. */
    private static boolean hidesABoard(RocketView site) {
        return site.level().stands().stream().map(RocketSite.STANDS::get).anyMatch(at -> isBehindStrip(site.toWorld(at.x() / 16, BOARD_Y, at.z() / 16), BOARD_HALF, BOARD_WITHIN));
    }

    /** The rocket is off its pad and passes where the strip would be: the player looks up at it. */
    private static boolean hidesTheRocket(RocketView site) {
        if (site.seconds < site.timing.liftoff || site.seconds >= site.timing.seated()) {
            return false;
        }
        double x = site.pose.get(RocketBone.SHIP, RocketPose.X) / 16, foot = (RocketMotion.PAD + site.pose.get(RocketBone.SHIP, RocketPose.Y)) / 16, z = site.pose.get(RocketBone.SHIP, RocketPose.Z) / 16;
        return IntStream.rangeClosed(0, HULL_POINTS).anyMatch(i -> isBehindStrip(site.toWorld(x, foot + site.level().tip() / 16 * i / HULL_POINTS, z), HULL_HALF, Double.MAX_VALUE));
    }

    /** How much of the picture's height the strip takes now. */
    static float covers() {
        return covered * slide;
    }

    private static boolean isBehindStrip(Vec3 at, double half, double within) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        double top = Math.tan(Math.toRadians(mc.options.fov().get()) / 2), aspect = (double) mc.getWindow().getWidth() / mc.getWindow().getHeight();
        Vector3f to = at.subtract(camera.getPosition()).toVector3f();
        return isBehindStrip(to.dot(camera.getLookVector()), to.dot(camera.getUpVector()), to.dot(camera.getLeftVector()), top, aspect, covered, half, within);
    }

    /** Whether something {@code half} blocks around a point is drawn where the strip is, for a camera that sees {@code top} blocks up at one block away and a strip over the upper {@code covered} of the picture. */
    static boolean isBehindStrip(double ahead, double up, double left, double top, double aspect, double covered, double half, double within) {
        return ahead > 1 && ahead < within && Math.abs(left) < top * aspect * 0.3 * ahead + half && up + half > (1 - 2 * covered) * top * ahead && up - half < top * ahead;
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
        int w = isWide ? said + beside : NARROW, lineX = isWide ? 8 : 6;
        float fit = scale / (float) current;
        g.pose().pushPose();
        g.pose().scale(fit, fit, 1);
        FitScale.enter(fit);
        try {
            List<FormattedText> next = shown.next() == null ? List.of() : ArfKit.wrap(shown.next(), ArfKit.Font.LABEL, BrandPaint.SIZE, w - 2 * lineX, 2);
            int flightH = shown.flight() == null ? 0 : ROW_H, h = (isWide ? WIDE_H : NARROW_H) + flightH + next.size() * ROW_H;
            covered = ((h + TOP) * fit + below) / g.guiHeight();
            int centred = Math.round(g.guiWidth() / fit - w) / 2;
            int x = Math.round(ToastClearance.besideCards(new ToastClearance.Area(centred * fit, TOP * fit + below, w * fit, h * fit)) / fit), y = Math.round(-h + (h + TOP + below / fit) * in);
            BrandPaint.cutBox(g, x, y, w, h, 5, BrandPaint.HUD_GLASS);
            BrandPaint.cutEdge(g, x, y, w, h, 5, BrandPaint.EDGE);
            GuiLint.box(g, "panel", x, y, w, h, BrandPaint.EDGE, 0, "", false);
            int lineW = isWide ? w - beside : w - 12;
            lineX += x;
            ArfKit.lines(g, next, BrandPaint.SIZE, ROW_H, lineX, y + (isWide ? 23 : 30) + flightH, BrandPaint.TEXT);
            if (isWide) {
                ArfKit.text(g, ArfKit.fit(shown.said(), ArfKit.Font.LABEL, BrandPaint.SIZE, lineW), ArfKit.Font.LABEL, BrandPaint.SIZE, lineX, y + 5, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
                segments(g, lineX, y + 17, lineW, shown);
                flight(g, shown.flight(), lineX, y + 23, Math.min(lineW, NARROW - 12));
                int keyX = lineX + lineW + 10;
                BrandPaint.kbd(g, key, keyX, y + 6, BrandPaint.ACCENT);
                ArfKit.centredText(g, does, ArfKit.Font.BODY, BrandPaint.SIZE, keyX + keyW + 4, y + 6, 13, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            } else {
                ArfKit.lines(g, ArfKit.wrap(shown.said(), ArfKit.Font.LABEL, BrandPaint.SIZE, lineW, 2), BrandPaint.SIZE, 10, lineX, y + 4, BrandPaint.TEXT);
                segments(g, lineX, y + 25, lineW, shown);
                flight(g, shown.flight(), lineX, y + 30, lineW);
                BrandPaint.kbd(g, key, x + w - 6 - keyW, y + h - 16, BrandPaint.ACCENT);
                ArfKit.centredText(g, does, ArfKit.Font.BODY, BrandPaint.SIZE, lineX, y + h - 16, 13, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            }
        } finally {
            FitScale.exit();
            g.pose().popPose();
        }
    }

    /** Altitude on the left, speed on the right: each stays in its place while its digits change. */
    private static void flight(GuiGraphics g, @Nullable RocketTelemetry flight, float x, float y, float w) {
        if (flight == null) {
            return;
        }
        Locale locale = Minecraft.getInstance().options.languageCode.startsWith("fr") ? Locale.FRANCE : Locale.ROOT;
        ArfKit.text(g, Component.translatable("gui.arffornia.rocket.altitude", altitude(flight.kilometres(), locale)), ArfKit.Font.BODY, BrandPaint.SIZE, x, y, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        ArfKit.text(g, Component.translatable("gui.arffornia.rocket.speed", speed(flight.kilometresPerHour(), locale)), ArfKit.Font.BODY, BrandPaint.SIZE, x + w, y, BrandPaint.MUTED, TutorialPaint.Align.RIGHT);
    }

    static String altitude(double kilometres, Locale locale) {
        return String.format(locale, kilometres < 10 ? "%.1f" : "%.0f", kilometres);
    }

    /** In steps that can be read while they change. */
    static String speed(double kilometresPerHour, Locale locale) {
        int step = kilometresPerHour < 1000 ? 10 : 100;
        // The fonts have no narrow space.
        return String.format(locale, "%,d", Math.round(kilometresPerHour / step) * step).replace('\u202F', '\u00A0');
    }

    private static void segments(GuiGraphics g, float x, float y, float w, Shown shown) {
        float gap = 2, length = (w - gap * (shown.steps() - 1)) / shown.steps();
        for (int i = 0; i < shown.steps(); i++) {
            float from = x + i * (length + gap), done = i < shown.index() ? 1 : i == shown.index() ? shown.progress() : 0;
            ArfKit.chamfer(g, from, y, length, 3, 0, 0, 0, 0, IDLE_SEGMENT);
            if (done > 0) {
                BrandPaint.hGradient(g, from, y, length * done, 3, BrandPaint.GOLD, BrandPaint.ORANGE);
                BrandPaint.stripes(g, from, y, length * done, 3);
            }
        }
    }
}
