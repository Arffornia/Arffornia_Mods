package fr.thegostsniperfr.arffornia.earlywindow;

import static org.lwjgl.opengl.GL32C.*;

import java.nio.file.Files;
import java.util.concurrent.Future;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.ImmediateWindowHandler;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;

/**
 * The real provider hands its window over as Minecraft takes it, then the window changes size: the picture must follow,
 * and Minecraft's framebuffer bindings must stay. Exits with 1 and says what broke. Needs a display.
 */
public final class EarlyWindowHandOver {
    private static int failures;

    public static void main(String[] args) throws Exception {
        FMLPaths.loadAbsolutePaths(Files.createTempDirectory("arffornia-early-"));
        FMLConfig.load();
        var window = new ArfforniaEarlyWindow();
        Runnable tick = window.initialize(new String[] {
                "--fml.mcVersion", "1.21.1", "--fml.neoForgeVersion", "21.1.172", "--width", "854", "--height", "480" });
        var initRender = DisplayWindow.class.getDeclaredField("initializationFuture");
        initRender.setAccessible(true);
        check("the render thread is done with FML's config before FML loads it again", ((Future<?>) initRender.get(window)).isDone());
        FMLConfig.load();
        var early = ImmediateWindowHandler.class.getDeclaredField("earlyProgress");
        early.setAccessible(true);
        early.set(null, StartupNotificationManager.addProgressBar("EARLY", 0));
        for (int i = 0; i < 40; i++) {
            tick.run();
            Thread.sleep(20);
        }

        long id = window.setupMinecraftWindow(() -> 854, () -> 480, () -> "hand-over", () -> 0L);
        check("Minecraft holds the context", GLFW.glfwGetCurrentContext() == id);
        GL.createCapabilities();
        int minecraft = glGenFramebuffers();

        resize(id, 1280, 720);
        leaveStateOfAnAnimatedTexture();
        window.periodicTick();
        fits(window, "before the overlay", 1280, 720);
        check("fonts and pictures reset the skipped rows", glGetInteger(GL_UNPACK_SKIP_ROWS) == 0);

        resize(id, 1000, 600);
        leaveStateOfAnAnimatedTexture();
        glBindFramebuffer(GL_FRAMEBUFFER, minecraft);
        window.render(0xff);
        fits(window, "under the overlay", 1000, 600);
        check("the overlay still draws into Minecraft's framebuffer", glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) == minecraft);
        check("fonts reset the skipped rows under the overlay", glGetInteger(GL_UNPACK_SKIP_ROWS) == 0);
        check("no GL error", glGetError() == GL_NO_ERROR);
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void resize(long id, int width, int height) throws InterruptedException {
        GLFW.glfwSetWindowSize(id, width, height);
        int[] w = new int[1], h = new int[1];
        for (int i = 0; i < 100 && (w[0] != width || h[0] != height); i++) {
            Thread.sleep(20);
            GLFW.glfwPollEvents();
            GLFW.glfwGetFramebufferSize(id, w, h);
        }
        check("the window is " + width + "x" + height, w[0] == width && h[0] == height);
    }

    private static void leaveStateOfAnAnimatedTexture() {
        glPixelStorei(GL_UNPACK_SKIP_ROWS, 16);
    }

    private static void fits(ArfforniaEarlyWindow window, String when, int width, int height) {
        check("the picture fits the window " + when, window.context().width() == width && window.context().height() == height);
    }

    private static void check(String what, boolean holds) {
        System.out.println((holds ? "ok      " : "BROKEN  ") + what);
        if (!holds) failures++;
    }
}
