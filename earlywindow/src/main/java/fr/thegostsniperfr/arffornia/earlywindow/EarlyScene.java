package fr.thegostsniperfr.arffornia.earlywindow;

import static org.lwjgl.opengl.GL32C.*;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import javax.annotation.Nullable;
import net.neoforged.fml.earlydisplay.RenderElement;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The title screen's place, closer, under the loading screen's own logo, line of the day, progress bar and
 * texts, whose places are given in an 854x480 window. When the title screen is ready behind this window, these leave and
 * the place glides to where that screen draws it.
 */
final class EarlyScene implements AutoCloseable {
    static final String FIRST_FRAME_MARKER = "[arffornia-earlywindow] FIRST_FRAME";
    private static final Logger LOGGER = LoggerFactory.getLogger("ArfforniaEarlyWindow");
    private static final AtomicReference<Shot> SHOT = new AtomicReference<>();
    /** Test hook: told the start and end (nanoTime) of every paint. */
    static volatile java.util.function.BiConsumer<Long, Long> paintProbe;
    /** Test hook: only the place, without the brand, the bar and the texts. */
    static volatile boolean bare;
    private static final String NAME = "ARFFORNIA";
    private static final float WIDTH = 854, HEIGHT = 480, BRAND_X = 240, BRAND_Y = 320, BRAND_W = 374, BRAND_H = 104;
    private static final float BAR_X = 252, BAR_Y = 416, BAR_W = 350, BAR_H = 4, MOTD_MAX_WIDTH = 760;
    /** From the top of a line of Chakra Petch to the middle of its capitals, in em. */
    private static final float MIDDLE = 0.992f - 0.35f;
    private static final int PEACH = 0xffb36b, EMBER = 0xe0703c, STATUS = 0xa89fa6;
    private static final float READY_SHOWN = 0.35f, LEAVING = 0.3f, GLIDE = 0.55f;

    private record Shot(Path file, CompletableFuture<Path> done) {}

    private final EarlyStrings strings;
    private final String motd;
    private final String eyebrow;
    private final boolean still;
    private final EarlyClock clock = new EarlyClock();
    private final LoadingProgress progress = new LoadingProgress();
    private final EarlyPictures pictures;
    private final EarlyPen pen;
    @Nullable private TitleLayout layout;
    private int width, height;
    private float shown = LoadingProgress.LAUNCHER_SHARE, lastPaint;
    private boolean firstFrameAnnounced;

    EarlyScene(EarlyStrings strings, EarlyOptions options, String motd) {
        this.strings = strings;
        this.motd = motd;
        this.still = options.still();
        this.eyebrow = strings.get("gui.arffornia.brand.eyebrow", EarlyStrings.season());
        this.pictures = new EarlyPictures(options.place());
        this.pen = new EarlyPen(strings.alphabet(eyebrow, motd, NAME));
    }

    /** Test hook: the next painted frame is written to {@code file} as PNG. */
    static CompletableFuture<Path> requestShot(Path file) {
        var shot = new Shot(file, new CompletableFuture<>());
        SHOT.set(shot);
        return shot.done();
    }

    String place() {
        return pictures.name();
    }

    void paint(RenderElement.DisplayContext ctx) {
        long started = System.nanoTime();
        // Before the clock and the bars are read: a paint already under way when a shot is asked for shows the moment before.
        Shot shot = SHOT.getAndSet(null);
        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        pen.begin(ctx.elementShader(), Math.min(ctx.scaledWidth() / 1920f, ctx.scaledHeight() / 1080f));
        if (ctx.scaledWidth() != width || ctx.scaledHeight() != height) {
            fit(ctx.scaledWidth(), ctx.scaledHeight());
        }
        float now = clock.seconds(), t = still ? TitleScenery.STILL_AT : now;

        long ready = Long.getLong(TitleScenery.MENU_READY, 0);
        // All of it ends within the second NeoForge's overlay waits before it fades: the menu then opens on the same picture.
        float waiting = ready == 0 ? 0 : (System.nanoTime() - ready) / 1e9f, there = 1 - TitleScenery.clamp((waiting - READY_SHOWN) / LEAVING, 0, 1);
        float glide = TitleScenery.clamp((waiting - READY_SHOWN) / GLIDE, 0, 1);

        TitleScenery.night(pen, layout);
        if (pictures.place() != null) {
            TitleScenery.place(pen, layout, pictures.name(), pictures.place(), pictures, 0, 0, still ? 0 : 1 - glide * glide * (3 - 2 * glide), still, t, 1);
        }
        TitleScenery.veil(pen, layout, 1 - there);
        veil(there);
        TitleScenery.dust(pen, layout, t);
        if (!bare) loading(progress.update(bars(), now), now, waiting > 0, there);
        pen.end();
        glActiveTexture(unit);
        announceFirstFrame();

        var probe = paintProbe;
        if (probe != null) {
            glFinish();
            probe.accept(started, System.nanoTime());
        }
        if (shot != null) {
            writeShot(shot, ctx);
        }
    }

    private void fit(int w, int h) {
        if (layout == null) pictures.upload();
        width = w;
        height = h;
        layout = TitleLayout.of(w, h);
        pen.forgetFonts();
    }

    /** Dark enough under the texts for every place, and clear over its machines. */
    private void veil(float strength) {
        float w = layout.width(), h = layout.height();
        pen.rect(0, 0, w, h, TitleScenery.night(0.12f * strength));
        pen.gradient(0, h * 0.46f, w, h * 0.2f, TitleScenery.night(0), TitleScenery.night(0.84f * strength), false);
        pen.gradient(0, h * 0.66f, w, h * 0.34f, TitleScenery.night(0.84f * strength), TitleScenery.night(0.92f * strength), false);
    }

    private void loading(LoadingProgress.Snapshot snap, float now, boolean ready, float alpha) {
        if (alpha == 0) return;
        if (ready) snap = new LoadingProgress.Snapshot(LoadingProgress.Stage.READY, 1, 0, 0);
        shown = still || EarlyClock.frozen() || ready ? snap.fraction() : shown + (snap.fraction() - shown) * (1 - (float) Math.exp((lastPaint - now) * 8));
        lastPaint = now;
        pen.k = Math.min(width / WIDTH, height / HEIGHT);
        pen.ox = (width - WIDTH * pen.k) / 2;
        pen.oy = (height - HEIGHT * pen.k) / 2;

        pen.image(pictures.id(EarlyPictures.BRAND), BRAND_X, BRAND_Y, BRAND_W, BRAND_H, alpha);
        if (pictures.id(EarlyPictures.BRAND) == 0) {
            pen.text(NAME, TitlePen.DISPLAY, 44, 0, WIDTH / 2, 354, TitlePen.alpha(alpha, PEACH), TitlePen.Align.CENTER);
        }
        if (BAR_W * shown >= 1) {
            pen.gradient(BAR_X, BAR_Y, BAR_W * shown, BAR_H, TitlePen.alpha(alpha, PEACH), TitlePen.alpha(alpha, mix(PEACH, EMBER, shown)), true);
        }
        line(eyebrow, 10.5f, WIDTH / 2, 318, 1.9f, TitlePen.alpha(alpha, PEACH), TitlePen.Align.CENTER);
        line(motd, pen.width(motd, EarlyPen.MEDIUM, 14) <= MOTD_MAX_WIDTH ? 14 : 12, WIDTH / 2, 385, 0, TitlePen.alpha(0.9f * alpha, 0xe6ecef), TitlePen.Align.CENTER);
        line(strings.get(snap.stage().key()), 10.5f, BAR_X, 427, 0.2f, TitlePen.alpha(alpha, STATUS), TitlePen.Align.LEFT);
        if (snap.total() > 0) {
            line(snap.current() + " / " + snap.total(), 10.5f, BAR_X + BAR_W, 427, 0.2f, TitlePen.alpha(alpha, STATUS), TitlePen.Align.RIGHT);
        }
        line(strings.get("gui.arffornia.title.disclaimer"), 10, WIDTH / 2, 457, 0.4f, TitlePen.alpha(0.55f * alpha, 0xffffff), TitlePen.Align.CENTER);
    }

    private void line(String text, float size, float x, float top, float tracking, int argb, TitlePen.Align align) {
        pen.text(text, EarlyPen.MEDIUM, size, 0, x, top + size * MIDDLE, argb, align, tracking / size, 0);
    }

    private static int mix(int from, int to, float share) {
        int out = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int a = from >> shift & 0xff, b = to >> shift & 0xff;
            out |= Math.round(a + (b - a) * share) << shift;
        }
        return out;
    }

    private void announceFirstFrame() {
        if (firstFrameAnnounced) return;
        firstFrameAnnounced = true;
        // The launcher splash watches the game's stdout for this exact line (spec 007 item 9).
        System.out.println(FIRST_FRAME_MARKER);
        System.out.flush();
        LOGGER.info("First frame drawn ({}x{}, {} s after the start of the window, language {})", width, height, clock.seconds(), strings.language());
    }

    private static List<LoadingProgress.Bar> bars() {
        return StartupNotificationManager.getCurrentProgress().stream()
                .map(pm -> new LoadingProgress.Bar(pm.name(), pm.steps(), pm.current()))
                .toList();
    }

    /** Gives back every picture and glyph. The window's context is current. */
    @Override
    public void close() {
        pictures.close();
        pen.close();
    }

    private static void writeShot(Shot shot, RenderElement.DisplayContext ctx) {
        int w = ctx.scaledWidth(), h = ctx.scaledHeight();
        ByteBuffer pixels = MemoryUtil.memAlloc(w * h * 4);
        try {
            glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            // The early framebuffer is presented flipped, so its first row is the top of the picture.
            if (STBImageWrite.stbi_write_png(shot.file().toString(), w, h, 4, pixels, w * 4)) {
                shot.done().complete(shot.file());
            } else {
                shot.done().completeExceptionally(new IllegalStateException("stbi_write_png failed for " + shot.file()));
            }
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }
}
