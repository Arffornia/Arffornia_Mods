package fr.thegostsniperfr.arffornia.earlywindow;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.neoforged.fml.earlydisplay.ColourScheme;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.earlydisplay.RenderElement;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL32C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Arffornia's early loading window, selected by {@code earlyWindowProvider = "arffornia"} in
 * config/fml.toml. FML 4 (NeoForge 1.21.1) has no theming API and NeoForge's loading overlay only
 * accepts a {@link DisplayWindow}, so this keeps FML's window, handoff and overlay and swaps what
 * is painted. The private fields used below are pinned to FML 4.0.x; a NeoForge bump must re-run
 * {@code :earlywindow:visualTest}.
 */
public class ArfforniaEarlyWindow extends DisplayWindow {
    public static final String NAME = "arffornia";
    private static final Logger LOGGER = LoggerFactory.getLogger("ArfforniaEarlyWindow");

    /** The place moves slowly: 30 pictures a second look the same as 60 and leave the processor to the loading. */
    private static final int PAINT_MILLIS = 33;
    private static final int INIT_RENDER_SECONDS = 10;
    private final PaintTurn paintTurn = new PaintTurn();
    private EarlyScene scene;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Runnable initialize(String[] arguments) {
        Path gameDir = FMLPaths.GAMEDIR.get();
        EarlyOptions options = EarlyOptions.read(gameDir);
        EarlyStrings strings = EarlyStrings.forLanguage(options.language());
        String motd = (options.hidesSplash() ? Optional.<String>empty() : MotdCache.read(gameDir, strings.language(), Clock.systemDefaultZone()))
                .orElseGet(() -> strings.get("gui.arffornia.title.tagline"));
        Runnable tick = super.initialize(arguments);
        // Only now: LWJGL is up, so its classes are not initialised by two threads at once.
        scene = new EarlyScene(strings, options, motd);
        // initRender was queued on the single render thread just before; a task queued now runs
        // after it and before the first 50 ms paint.
        ScheduledExecutorService renderThread = read("renderScheduler");
        renderThread.schedule(() -> paintTurn.run(this::takeOver), 2, TimeUnit.MILLISECONDS);
        waitForInitRender();
        return tick;
    }

    /**
     * FML loads fml.toml a second time right after this method, and its config is empty while it does: initRender, still
     * running on the render thread, then reads a null and the game crashes (FancyModLoader#473, open for 1.21.1).
     * A failure or a longer wait is left to setupMinecraftWindow, which reports both.
     */
    private void waitForInitRender() {
        Future<?> initRender = read("initializationFuture");
        try {
            initRender.get(INIT_RENDER_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            LOGGER.warn("The early window is not ready, loading goes on", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * DisplayWindow's version calls {@code getClass().getModule().addReads(...)} from FML's module,
     * which the JVM refuses once getClass() is this subclass in another module. Same work, from here.
     */
    @Override
    public void updateModuleReads(ModuleLayer layer) {
        Module neoforge = layer.findModule("neoforge").orElseThrow();
        getClass().getModule().addReads(neoforge);
        Class<?> overlay = Class.forName(neoforge, "net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay");
        Method newInstance = Arrays.stream(overlay.getMethods())
                .filter(m -> Modifier.isStatic(m.getModifiers()) && m.getName().equals("newInstance"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("NeoForgeLoadingOverlay.newInstance not found"));
        write("loadingOverlay", newInstance);
    }

    private void takeOver() {
        write("colourScheme", ColourScheme.BLACK);
        long window = read("window");
        withContext(window, () -> fitFramebuffer(window));
        write("elements", new SceneElements(this, scene));
        ScheduledExecutorService renderThread = read("renderScheduler");
        Method paint = method("renderThreadFunc");
        ScheduledFuture<?> fmlTick = read("windowTick");
        fmlTick.cancel(false);
        // The tick stays in windowTick, which FML cancels before handing the window to Minecraft.
        write("windowTick", renderThread.scheduleAtFixedRate(() -> paintTurn.run(() -> {
            if (!fits(window)) withContext(window, () -> fitFramebuffer(window));
            invoke(paint);
        }), 1, PAINT_MILLIS, TimeUnit.MILLISECONDS));
        LOGGER.info("Arffornia early window active ({}x{}, {})", context().width(), context().height(), scene.place());
    }

    @Override
    public long setupMinecraftWindow(IntSupplier width, IntSupplier height, Supplier<String> title, LongSupplier monitor) {
        paintTurn.end();
        return super.setupMinecraftWindow(width, height, title, monitor);
    }

    /** Between the hand-over and the loading overlay FML paints from here, on Minecraft's thread and without its size callbacks. */
    @Override
    public void periodicTick() {
        if (paintTurn.isOver()) {
            long window = read("window");
            if (!fits(window)) {
                fitFramebuffer(window);
                write("fbWidth", context().width());
                write("fbHeight", context().height());
            }
        }
        super.periodicTick();
    }

    /** The loading overlay's frames, on Minecraft's thread: the window may have changed size, by the full screen option for one. */
    @Override
    public void render(int alpha) {
        long window = read("window");
        if (!fits(window)) fitFramebuffer(window);
        super.render(alpha);
    }

    @Override
    public void close() {
        scene.close();
        super.close();
    }

    private boolean fits(long window) {
        int[] size = size(window);
        return size[0] <= 0 || size[1] <= 0 || context().width() == size[0] && context().height() == size[1] && context().scale() == 1;
    }

    /** GLFW only answers on the main thread: the paint thread reads what FML's window callbacks noted. */
    private int[] size(long window) {
        if (!paintTurn.isOver()) return new int[] { this.<Integer>read("fbWidth"), this.<Integer>read("fbHeight") };
        int[] w = new int[1], h = new int[1];
        GLFW.glfwGetFramebufferSize(window, w, h);
        return new int[] { w[0], h[0] };
    }

    private static void withContext(long window, Runnable work) {
        GLFW.glfwMakeContextCurrent(window);
        try {
            work.run();
        } finally {
            GLFW.glfwMakeContextCurrent(0);
        }
    }

    /**
     * FML paints 854x480 times earlyWindowFBScale and stretches that into the window with bars around it. The title screen
     * covers the window pixel for pixel, so this framebuffer has the window's own size. The window's context is current.
     */
    private void fitFramebuffer(long window) {
        int[] size = size(window);
        if (size[0] <= 0 || size[1] <= 0) return;
        RenderElement.DisplayContext old = context();
        var fitted = new RenderElement.DisplayContext(size[0], size[1], 1, old.elementShader(), ColourScheme.BLACK, old.performance());
        // Minecraft remembers which texture each unit holds, and its loading overlay draws into the framebuffer bound now:
        // the new framebuffer must not change either behind its back.
        int drawn = GL32C.glGetInteger(GL32C.GL_DRAW_FRAMEBUFFER_BINDING), readFrom = GL32C.glGetInteger(GL32C.GL_READ_FRAMEBUFFER_BINDING);
        int unit = GL32C.glGetInteger(GL32C.GL_ACTIVE_TEXTURE);
        GL32C.glActiveTexture(GL32C.GL_TEXTURE0);
        int bound = GL32C.glGetInteger(GL32C.GL_TEXTURE_BINDING_2D);
        try {
            Class<?> type = Class.forName("net.neoforged.fml.earlydisplay.EarlyFramebuffer");
            var make = type.getDeclaredConstructor(RenderElement.DisplayContext.class);
            make.setAccessible(true);
            Object before = read("framebuffer");
            write("framebuffer", make.newInstance(fitted));
            type.getMethod("close").invoke(before);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("FML EarlyFramebuffer changed: update the Arffornia early window", e);
        } finally {
            // The overlay's last texture was the old framebuffer's, now deleted; it binds the new one in this same frame.
            GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, GL32C.glIsTexture(bound) ? bound : 0);
            GL32C.glActiveTexture(unit);
            GL32C.glBindFramebuffer(GL32C.GL_DRAW_FRAMEBUFFER, drawn);
            GL32C.glBindFramebuffer(GL32C.GL_READ_FRAMEBUFFER, readFrom);
        }
        write("context", fitted);
    }

    private static Method method(String name) {
        try {
            Method m = DisplayWindow.class.getDeclaredMethod(name);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("FML DisplayWindow." + name + " changed: update the Arffornia early window", e);
        }
    }

    private void invoke(Method m) {
        try {
            m.invoke(this);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("FML DisplayWindow." + m.getName() + " failed", e);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T read(String name) {
        try {
            return (T) field(name).get(this);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("FML DisplayWindow." + name + " changed: update the Arffornia early window", e);
        }
    }

    private void write(String name, Object value) {
        try {
            field(name).set(this, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("FML DisplayWindow." + name + " changed: update the Arffornia early window", e);
        }
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field f = DisplayWindow.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /**
     * DisplayWindow paints with {@code elements.removeIf(e -> !e.render(...))}; this list paints the
     * scene there instead, and ignores the Mojang logo NeoForge adds for the overlay phase.
     */
    static final class SceneElements extends ArrayList<RenderElement> {
        private final transient DisplayWindow window;
        private final transient EarlyScene scene;

        SceneElements(DisplayWindow window, EarlyScene scene) {
            this.window = window;
            this.scene = scene;
        }

        @Override
        public boolean removeIf(Predicate<? super RenderElement> filter) {
            scene.paint(window.context());
            return false;
        }

        @Override
        public boolean add(RenderElement element) {
            return false;
        }

        @Override
        public void add(int index, RenderElement element) {}

        @Override
        public boolean addAll(java.util.Collection<? extends RenderElement> c) {
            return false;
        }
    }

    static List<String> requiredFields() {
        return List.of("renderScheduler", "initializationFuture", "colourScheme", "context", "elements", "loadingOverlay", "window", "framebuffer", "windowTick", "fbWidth", "fbHeight");
    }
}
