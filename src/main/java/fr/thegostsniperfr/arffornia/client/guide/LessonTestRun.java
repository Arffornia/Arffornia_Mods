package fr.thegostsniperfr.arffornia.client.guide;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.help.HelpScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys;
import fr.thegostsniperfr.arffornia.client.tutorial.WelcomeScreen;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

/**
 * {@code make lesson-check}, inert unless {@code -Darffornia.lessons.check=<dir>} is set: opens a lesson the way a player
 * does, from the help key and a question, plays its steps, turns it with the mouse, reads the resources again, times its
 * frames, and checks that closing it frees its world. Writes pictures and report.txt, then halts.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class LessonTestRun {
    private static final String OUT = System.getProperty("arffornia.lessons.check");
    private static final String PAGE = "lessons/connect_chests";
    private static final int FRAMES = 1500;
    private static final int REOPENED = 100;
    private static final long WORLD_MS = 8000;
    private static final long GIVE_UP_MS = 120_000;

    private record Task(String name, Runnable start, BooleanSupplier isDone) {
    }

    private static final Deque<Task> TASKS = new ArrayDeque<>();
    private static final List<String> REPORT = new ArrayList<>();
    private static final List<WeakReference<Object>> WORLDS = new ArrayList<>();
    private static final long[] TIMES = new long[FRAMES];
    @Nullable
    private static Task running;
    private static long startedAt;
    private static long lastFrame;
    private static int frame;
    private static boolean isWorldAsked;
    private static boolean hasClosedWelcome;
    private static CompletableFuture<Void> reload = CompletableFuture.completedFuture(null);

    private LessonTestRun() {
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        if (OUT == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.level == null) {
                if (!isWorldAsked && mc.getOverlay() == null && mc.screen instanceof TitleScreen || !isWorldAsked && mc.getOverlay() == null
                        && mc.screen instanceof fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen) {
                    isWorldAsked = true;
                    createWorld(mc);
                }
                return;
            }
            if (running == null) {
                plan(mc);
                next();
            } else if (running.isDone().getAsBoolean()) {
                if (TASKS.isEmpty()) {
                    finish(0);
                }
                next();
            } else if (waited() > GIVE_UP_MS) {
                throw new IllegalStateException("Stuck at: " + running.name());
            }
        } catch (Exception e) {
            Arffornia.LOGGER.error("Lesson check failed at {}", running == null ? "the start" : running.name(), e);
            REPORT.add("FAILED at " + (running == null ? "the start" : running.name()) + ": " + e);
            finish(1);
        }
    }

    private static void next() {
        running = TASKS.removeFirst();
        startedAt = Util.getMillis();
        running.start().run();
    }

    private static long waited() {
        return Util.getMillis() - startedAt;
    }

    private static void finish(int code) {
        try {
            Files.createDirectories(Path.of(OUT));
            Files.write(Path.of(OUT, "report.txt"), REPORT);
        } catch (IOException e) {
            Arffornia.LOGGER.error("Lesson check report", e);
        }
        Runtime.getRuntime().halt(code);
    }

    private static void plan(Minecraft mc) {
        add("the world settles and the welcome card is closed", () -> {
        }, () -> {
            if (mc.screen instanceof WelcomeScreen) {
                mc.setScreen(null);
                hasClosedWelcome = true;
            }
            return waited() > WORLD_MS && hasClosedWelcome && mc.screen == null;
        });
        add("the help key", () -> KeyMapping.click(TutorialKeys.HELP.getKey()), 1500);
        add("the question", () -> {
            HelpScreen help = require(HelpScreen.class);
            for (char typed : (mc.options.languageCode.startsWith("fr") ? "relier deux coffres" : "connect two chests").toCharArray()) {
                help.charTyped(typed, 0);
            }
        }, 500);
        shot("search");
        add("Enter opens the first answer", () -> require(HelpScreen.class).keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0), 300);
        add("a lesson is open", () -> {
            require(LessonScreen.class);
            REPORT.add("search: Enter on the question opens the lesson");
        }, 200);
        shot("step1_laying");
        for (int step = 1; step <= 4; step++) {
            int shown = step;
            add("step " + step, () -> require(LessonScreen.class).keyPressed(GLFW.GLFW_KEY_0 + shown, 0, 0), 4500);
            shot("step" + step);
        }
        add("turned with the mouse", () -> {
            LessonScreen screen = require(LessonScreen.class);
            screen.mouseClicked(200, 200, InputConstants.MOUSE_BUTTON_LEFT);
            screen.mouseDragged(320, 160, InputConstants.MOUSE_BUTTON_LEFT, 120, -40);
            screen.mouseReleased(320, 160, InputConstants.MOUSE_BUTTON_LEFT);
        }, 500);
        shot("turned");
        add("night falls, and Enter goes on from the last step", () -> {
            mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().overworld().setDayTime(18000));
            LessonScreen screen = require(LessonScreen.class);
            screen.show(2);
            screen.children().stream().filter(SheetButton.class::isInstance).reduce((first, second) -> second).ifPresent(next -> {
                screen.mouseClicked(((SheetButton) next).getX() * (double) screen.fitScale() + 5, ((SheetButton) next).getY() * (double) screen.fitScale() + 5, InputConstants.MOUSE_BUTTON_LEFT);
            });
            screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            require(LessonScreen.class);
            REPORT.add("keys: Enter after a click on the last \"next\" does not break the page");
        }, 4500);
        shot("night");
        add("resources read again", () -> reload = mc.reloadResourcePacks(), () -> reload.isDone() && mc.getOverlay() == null && waited() > 3000);
        add("still open", () -> REPORT.add("reload: " + require(LessonScreen.class).getClass().getSimpleName() + " still open"), 4000);
        shot("reloaded");
        add("closed", () -> mc.setScreen(null), 1500);
        time("no screen");
        add("machine sheet", () -> MachineSheetScreen.open("assembler", null), 1500);
        time("machine sheet");
        for (int step : new int[] {0, 3}) {
            add("lesson", () -> LessonScreen.openForTests(PAGE, step), 1500);
            time("lesson step " + (step + 1));
        }
        add("opened " + REOPENED + " times", () -> {
            long from = System.nanoTime();
            for (int i = 0; i < REOPENED; i++) {
                LessonScreen.openForTests(PAGE, i % 4);
                WORLDS.add(new WeakReference<>(require(LessonScreen.class).view().world()));
            }
            REPORT.add(String.format(Locale.ROOT, "open: %.2f ms on average", (System.nanoTime() - from) / 1e6 / REOPENED));
            mc.setScreen(null);
        }, 1000);
        add("freed", System::gc, () -> {
            if (waited() < 3000) {
                return false;
            }
            System.gc();
            return waited() > 6000;
        });
        add("the count of what is left", () -> {
            long left = WORLDS.stream().filter(world -> world.get() != null).count();
            REPORT.add("leak: " + left + " of " + REOPENED + " scene worlds still in memory after closing");
            if (left > 0) {
                throw new IllegalStateException(left + " scene worlds are still held");
            }
        }, 0);
    }

    private static void add(String name, Runnable start, long waitMs) {
        add(name, start, () -> waited() >= waitMs);
    }

    private static void add(String name, Runnable start, BooleanSupplier isDone) {
        TASKS.add(new Task(name, start, isDone));
    }

    private static void shot(String name) {
        add("shot " + name, () -> {
            try (NativeImage image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
                Files.createDirectories(Path.of(OUT));
                image.writeToFile(Path.of(OUT, name + ".png"));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, 0);
    }

    private static void time(String what) {
        add("time " + what, () -> {
            frame = -1;
            lastFrame = System.nanoTime();
        }, () -> {
            long now = System.nanoTime();
            if (frame >= 0) {
                TIMES[frame] = now - lastFrame;
            }
            lastFrame = now;
            if (++frame < FRAMES) {
                return false;
            }
            long[] sorted = TIMES.clone();
            Arrays.sort(sorted);
            REPORT.add(String.format(Locale.ROOT, "frame, %s: median %.2f ms, 99 %% under %.2f ms", what, sorted[FRAMES / 2] / 1e6, sorted[FRAMES * 99 / 100] / 1e6));
            return true;
        });
    }

    private static <T> T require(Class<T> screen) {
        Object open = Minecraft.getInstance().screen;
        if (!screen.isInstance(open)) {
            throw new IllegalStateException("Expected " + screen.getSimpleName() + ", found " + open);
        }
        return screen.cast(open);
    }

    private static void createWorld(Minecraft mc) {
        String name = "arffornia-lessons";
        mc.createWorldOpenFlows().createFreshLevel(name, new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(0L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
    }
}
