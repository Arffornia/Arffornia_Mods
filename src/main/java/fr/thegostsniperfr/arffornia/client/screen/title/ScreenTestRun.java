package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Layer 2 of the spec 007 screen tests, inert unless {@code -Darffornia.screens.test=<dir>} is set
 * (the {@code clientScreens} dev run): screenshots the title screen at each GUI scale in the language
 * of {@code options.txt} once it has rendered for a while, writes the GL renderer next to them, then
 * halts. With WebGUI loaded, closing the TTF fonts (on a language switch's reload or on a normal quit)
 * crashed the JVM in libharfbuzz on the Ubuntu CI runner: one run per language, no clean shutdown.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class ScreenTestRun {
    static final String PROPERTY = "arffornia.screens.test";
    private static final int FRAMES = 60;
    private static final long SETTLE_MS = 4000;
    /**
     * {@code -Darffornia.screens.shots=gui3-mill-mods-key-854x480,gui2-still} overrides the shots. Words: a GUI scale (0 is
     * Minecraft's auto), a window size, a place, the selected tile, {@code key} (chosen with the keyboard), the server
     * ({@code online}, {@code checking}, {@code offline}), {@code first} or {@code stage} (the player's progression) and
     * {@code still} (panorama speed 0).
     */
    private static final List<String> SHOTS = Arrays.stream(System.getProperty("arffornia.screens.shots",
            Arrays.stream(System.getProperty("arffornia.screens.scales", "2,4").split(",")).map(v -> "gui" + v.strip()).collect(Collectors.joining(","))).split(",")).toList();
    private static final List<String> TILES = List.of("play", "single", "mile", "mods", "options", "quit", "news", "prev", "next", "auto");
    private static int next;
    private static int frames;
    private static int resizing;
    private static long shownAt;
    private static boolean started;

    private ScreenTestRun() {}

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        String dir = System.getProperty(PROPERTY);
        if (dir == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null || !(mc.screen instanceof ArfTitleScreen)) return;
        try {
            step(mc, Path.of(dir));
        } catch (Exception e) {
            Arffornia.LOGGER.error("Screen test failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    private static void step(Minecraft mc, Path dir) throws IOException {
        if (!started) {
            started = true;
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("gl.txt"), GlUtil.getRenderer() + "\n" + GlUtil.getOpenGLVersion() + "\n", StandardCharsets.UTF_8);
        }
        if (next >= SHOTS.size()) {
            Arffornia.LOGGER.info("Screen test done: {} shots in {}", SHOTS.size(), dir);
            Runtime.getRuntime().halt(0);
            return;
        }
        if (shownAt == 0) {
            show(mc, List.of(SHOTS.get(next).split("-")));
            return;
        }
        if (++frames < FRAMES || Util.getMillis() - shownAt < SETTLE_MS) return;
        Path file = dir.resolve("title.%s.%s.png".formatted(mc.options.languageCode, SHOTS.get(next)));
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(file);
        }
        Arffornia.LOGGER.info("Screen test wrote {}", file);
        next++;
        shownAt = 0;
    }

    private static void show(Minecraft mc, List<String> words) {
        String[] size = words.stream().filter(w -> w.matches("\\d+x\\d+")).findFirst().orElse("1920x1080").split("x");
        int width = Integer.parseInt(size[0]), height = Integer.parseInt(size[1]);
        if (mc.getWindow().getWidth() != width || mc.getWindow().getHeight() != height) {
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), width, height);
            // The new size arrives with the window's own event, a few frames later; a display that refuses it is shot as it is.
            if (++resizing < FRAMES) return;
        }
        resizing = 0;
        mc.options.guiScale().set(words.stream().filter(w -> w.startsWith("gui")).findFirst().map(w -> Integer.parseInt(w.substring(3))).orElse(0));
        mc.options.panoramaSpeed().set(words.contains("still") ? 0.0 : 1.0);
        mc.resizeDisplay();
        ArfTitleScreen screen = new ArfTitleScreen();
        mc.setScreen(screen);
        screen.show(word(words, ClientConfig.TitlePlace.values()), words.stream().filter(TILES::contains).findFirst().orElse(null), words.contains("key"),
                word(words, TitleStatus.Server.values()), words.contains("first") ? progression(1, 0) : words.contains("stage") ? progression(2, 4) : null);
        frames = 0;
        shownAt = Util.getMillis();
    }

    @Nullable
    private static <E extends Enum<E>> E word(List<String> words, E[] values) {
        return Arrays.stream(values).filter(v -> words.contains(v.name().toLowerCase(Locale.ROOT))).findFirst().orElse(null);
    }

    private static ArfforniaApiDtos.ProgressionState progression(int stage, int done) {
        List<ArfforniaApiDtos.CompletedMilestone> completed = done == 0 ? List.of() : Collections.nCopies(done, null);
        return new ArfforniaApiDtos.ProgressionState(1, 1, false, stage, null, completed, List.of(new ArfforniaApiDtos.StageState(stage, true, done, 9, 0.7)));
    }
}
