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
 * The title screen before its menu: the same place, veil, brand and line of the day at the same pixels
 * ({@link TitleScenery}), and a progress block where the menu puts its place switch. When the title screen opens behind
 * this window, only the block goes and the plates come.
 */
final class EarlyScene implements AutoCloseable {
    static final String FIRST_FRAME_MARKER = "[arffornia-earlywindow] FIRST_FRAME";
    private static final Logger LOGGER = LoggerFactory.getLogger("ArfforniaEarlyWindow");
    private static final AtomicReference<Shot> SHOT = new AtomicReference<>();
    /** Test hook: told the start and end (nanoTime) of every paint. */
    static volatile java.util.function.BiConsumer<Long, Long> paintProbe;
    private static final String NAME = "ARFFORNIA";
    private static final float BAR_WIDTH = 760, PADDING = 20, FILL_INSET = 4, TEXT = 25, READY_SHOWN = 0.5f, LEAVING = 0.35f, SPLASH_MEASURE = 48;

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
    @Nullable private SplashLayout splash;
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

        TitleScenery.night(pen, layout);
        if (pictures.place() != null) {
            TitleScenery.place(pen, layout, pictures.name(), pictures.place(), pictures, 0, 0, still, t, 1);
        }
        TitleScenery.veil(pen, layout, t);
        TitleScenery.column(pen, () -> {
            TitleScenery.brand(pen, layout, eyebrow, pictures.word(), pictures);
            if (pictures.id(TitleScenery.WORD) == 0) {
                pen.text(NAME, TitlePen.DISPLAY, 124, 0, TitleLayout.MARGIN, TitleLayout.COLUMN_TOP + 91, TitleScenery.AMBER, TitlePen.Align.LEFT);
            }
            if (splash != null) {
                pen.splash(splash, TitleScenery.splashX(pictures.word()), TitleScenery.splashY(splash), still ? 1 : SplashLayout.pulse(t));
            }
        });
        long ready = Long.getLong(TitleScenery.MENU_READY, 0);
        loading(progress.update(bars(), now), now, ready == 0 ? 0 : (System.nanoTime() - ready) / 1e9f);
        TitleScenery.disclaimer(pen, layout, strings.get("gui.arffornia.title.disclaimer"));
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
        splash = motd.isEmpty() ? null : SplashLayout.of(motd, s -> pen.width(s, TitlePen.DISPLAY, (int) SPLASH_MEASURE) / SPLASH_MEASURE);
    }

    /** {@code ready}: seconds since the menu waits behind. The plate then says so and leaves before the place switch comes up in its place. */
    private void loading(LoadingProgress.Snapshot snap, float now, float ready) {
        if (ready > 0) snap = new LoadingProgress.Snapshot(LoadingProgress.Stage.READY, 1, 0, 0);
        float leaving = TitleScenery.clamp((ready - READY_SHOWN) / LEAVING, 0, 1);
        if (leaving == 1) return;
        shown = still || EarlyClock.frozen() || ready > 0 ? snap.fraction() : shown + (snap.fraction() - shown) * (1 - (float) Math.exp((lastPaint - now) * 8));
        lastPaint = now;
        TitleLayout.Bar place = layout.bar(0, 0);
        // A plate that stands on the place switch's lower edge: the texts stay readable over any machine behind.
        float x = place.x(), bottom = place.y() + place.h(), h = 2 * place.h();
        if (!still) bottom += Math.round(leaving * leaving * (layout.height() - bottom + h) * layout.k()) / layout.k();
        float capitals = 0.7f * Math.max(TEXT, layout.atLeast(13) / layout.k()), groove = h * 0.3f, padding = (h * 0.56f - capitals) / 2, y = bottom - h, line = y + padding + capitals / 2;
        float grooveX = x + PADDING, grooveY = bottom - padding - groove, room = BAR_WIDTH - 2 * PADDING, fill = (room - 2 * FILL_INSET) * shown;
        String stage = strings.get(snap.stage().key());
        if (snap.total() > 0) stage = strings.get("gui.arffornia.loading.count", stage, snap.current(), snap.total());
        TitleScenery.block(pen, x, y, BAR_WIDTH, h, TitleScenery.KEY);
        pen.text(stage, TitlePen.DISPLAY, TEXT, layout.atLeast(13), grooveX, line, TitleScenery.INK, TitlePen.Align.LEFT);
        pen.text(strings.get("gui.arffornia.loading.percent", (int) (shown * 100 + 0.5f)), TitlePen.DISPLAY, TEXT, layout.atLeast(13), grooveX + room, line,
                TitleScenery.AMBER, TitlePen.Align.RIGHT);
        pen.rect(grooveX, grooveY, room, groove, TitleScenery.KEY[0]);
        if (fill * pen.k >= 2) TitleScenery.block(pen, grooveX + FILL_INSET, grooveY + FILL_INSET, fill, groove - 2 * FILL_INSET, TitleScenery.LIT);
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
