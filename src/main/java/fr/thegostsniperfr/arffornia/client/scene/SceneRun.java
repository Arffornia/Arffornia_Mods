package fr.thegostsniperfr.arffornia.client.scene;

import fr.thegostsniperfr.arffornia.scene.RocketDemo;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.jei.AcceleratorRecipeCategory;
import fr.thegostsniperfr.arffornia.client.jei.ArfforniaJeiPlugin;
import fr.thegostsniperfr.arffornia.client.rocket.RocketSceneHooks;
import fr.thegostsniperfr.arffornia.client.screen.smelter.MachineMotion;
import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterScreen;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.multiblock.ElevatorPreview;
import fr.thegostsniperfr.arffornia.client.rocket.QuayRenderer;
import net.minecraft.core.BlockPos;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.client.multiblock.MultiblockHologram;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.scene.ChoiceScene;
import fr.thegostsniperfr.arffornia.scene.CosmeticsScene;
import fr.thegostsniperfr.arffornia.scene.FarLaunchScene;
import fr.thegostsniperfr.arffornia.scene.GuideLabelsScene;
import fr.thegostsniperfr.arffornia.scene.MachineLifeScene;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dev screenshot harness ({@code make scene SCENE=<name>}), inert unless {@code -Darffornia.scene=<name>} is set (the
 * {@code clientScene} run): creates a flat creative world (real terrain for a zone preview), has {@link SceneBuilder} build the scene on the integrated
 * server, then for each shot moves the camera, waits until the chunks are compiled and the server condition holds,
 * screenshots to {@code -Darffornia.scene.out} and halts. Halting skips the WebGUI font teardown that crashes on quit
 * (see {@code ScreenTestRun}).
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class SceneRun {
    static final String PROPERTY = "arffornia.scene";
    /** A shot whose name ends with this opens JEI on the Particle Accelerator recipes. */
    public static final String JEI_SUFFIX = "_jei";
    /** A Smelter screen shot that plays an arrival: frame by frame, or held at {@code _at<ms>} (a frame-time shot). */
    private static final Pattern ENTRY = Pattern.compile("_arrival(?:_at(\\d+))?");
    private static final int FPS_FRAMES = Integer.getInteger("arffornia.scene.fpsFrames", 600);
    private static final String WORLD = "arffornia-scene";
    private static final String ZONE_PREFIX = "zone:";
    private static final long ZONE_SEED = 20261208L;
    private static final int SETTLE_TICKS = 40;
    private static final int MIN_SHOT_TICKS = 30;
    private static final int MAX_SHOT_TICKS = 20 * 60;
    private static final long TIMEOUT_MS = Long.getLong("arffornia.scene.timeoutMs", 8 * 60 * 1000);

    public static boolean active() {
        return System.getProperty(PROPERTY) != null;
    }

    private enum Phase { TITLE, LOADING, SHOOTING, PLAYING }

    private static Phase phase = Phase.TITLE;
    private static long startedAt;
    private static int ticks;
    private static List<Shot> shots = List.of();
    private static int next;
    private static boolean captureArmed;
    private static int frame;
    private static int frameTicks;
    private static final List<String> written = new ArrayList<>();
    private static final List<String> frameTimes = new ArrayList<>();
    private static final List<Long> frameNanos = new ArrayList<>();
    private static boolean timingFrames;
    private static long lastFrameNanos;

    private static final int OPENING_FRAMES = 60;
    private static final List<Long> openingNanos = new ArrayList<>();
    private static final List<String> openings = new ArrayList<>();
    private static boolean timingOpening;

    private SceneRun() {
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        String scene = System.getProperty(PROPERTY);
        if (scene == null) {
            return;
        }
        try {
            tick(Minecraft.getInstance(), scene);
        } catch (Exception e) {
            Arffornia.LOGGER.error("Scene run failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (phase == Phase.PLAYING) {
            RocketDemo.tick(event.getServer());
        }
    }

    private static void tick(Minecraft mc, String scene) throws Exception {
        if (startedAt == 0) {
            startedAt = Util.getMillis();
        }
        if (phase == Phase.PLAYING) {
            return;
        }
        if (Util.getMillis() - startedAt > TIMEOUT_MS) {
            throw new IllegalStateException("Scene run timed out in phase " + phase + " at shot " + next);
        }
        switch (phase) {
            case TITLE -> {
                if (mc.getOverlay() == null && (mc.screen instanceof TitleScreen || mc.screen instanceof ArfTitleScreen)) {
                    createWorld(mc, scene);
                    phase = Phase.LOADING;
                    ticks = 0;
                }
            }
            case LOADING -> {
                IntegratedServer server = mc.getSingleplayerServer();
                if (mc.player == null || mc.level == null || server == null || server.getPlayerList().getPlayers().isEmpty()) {
                    return;
                }
                if (++ticks < SETTLE_TICKS) {
                    return;
                }
                if (scene.equals(RocketDemo.SCENE)) {
                    server.execute(() -> RocketDemo.start(server));
                    phase = Phase.PLAYING;
                    return;
                }
                mc.options.hideGui = true;
                shots = server.submit(() -> SceneBuilder.build(server, scene)).join();
                Arffornia.LOGGER.info("Scene {}: {} shots", scene, shots.size());
                if (scene.equals("elevator")) {
                    requireElevatorRenderer(mc);
                }
                phase = Phase.SHOOTING;
                startShot(mc, server);
            }
            case SHOOTING -> {
                IntegratedServer server = mc.getSingleplayerServer();
                Shot shot = shots.get(next);
                aim(mc, shot);
                ticks++;
                if (frame > 0) {
                    if (!captureArmed && ++frameTicks >= Shot.FRAME_TICKS) {
                        frameTicks = 0;
                        armOpening(shot);
                        captureArmed = true;
                    }
                    return;
                }
                RocketSceneHooks.tick(mc, server, shot.name(), ticks);
                if (RocketSceneHooks.busy()) {
                    ticks = 0;
                    return;
                }
                if (captureArmed || ticks < MIN_SHOT_TICKS || !mc.levelRenderer.hasRenderedAllSections()) {
                    return;
                }
                if (shot.name().endsWith(Shot.OPENING_SUFFIX) && mc.screen == null) {
                    boolean isReady = server.submit(() -> shot.ready().test(server)).join();
                    if (isReady && !timingOpening) {
                        timingOpening = true;
                        shot.openMenu().ifPresentOrElse(pos -> server.execute(() -> openMenu(server, pos)), () -> mc.setScreen(new InventoryScreen(mc.player)));
                    }
                    return;
                }
                if (shot.openMenu().isPresent() && !(mc.screen instanceof AbstractContainerScreen<?>)) {
                    return;
                }
                if (shot.name().endsWith(JEI_SUFFIX) && mc.screen == null && ArfforniaJeiPlugin.RUNTIME != null) {
                    ArfforniaJeiPlugin.RUNTIME.getRecipesGui().showTypes(List.of(AcceleratorRecipeCategory.TYPE));
                    return;
                }
                Optional<ChoiceScene.Page> choice = ChoiceScene.page(shot);
                if (choice.isPresent() && mc.screen == null) {
                    if (ArfforniaJeiPlugin.RUNTIME != null) {
                        ChoiceShots.open(ArfforniaJeiPlugin.RUNTIME, choice.get());
                        ticks = 0;
                    }
                    return;
                }
                if (timingOpening) {
                    return;
                }
                boolean ready = server.submit(() -> shot.ready().test(server)).join();
                if (!ready && ticks < MAX_SHOT_TICKS) {
                    return;
                }
                if (!ready) {
                    Arffornia.LOGGER.warn("Scene shot {}: condition never held, shooting anyway", shot.name());
                }
                if (shot.name().endsWith(Shot.FPS_SUFFIX) && frameNanos.size() < FPS_FRAMES) {
                    if (!timingFrames) {
                        RocketSceneHooks.startTiming();
                    }
                    timingFrames = true;
                    return;
                }
                armOpening(shot);
                captureArmed = true;
            }
        }
    }

    /** An arrival shot is taken at a forced time, 33 ms per frame, so its GIF plays at real speed. */
    private static void armOpening(Shot shot) {
        Matcher entry = ENTRY.matcher(shot.name());
        if (entry.find() && entry.group(1) == null) {
            SmelterScreen.forcedOpenMillis = frame * 33.0F;
        }
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        if (timingFrames && lastFrameNanos != 0 && frameNanos.size() < FPS_FRAMES) {
            frameNanos.add(now - lastFrameNanos);
        }
        if (timingOpening) {
            timeOpening(now - lastFrameNanos);
        }
        lastFrameNanos = now;
        if (!captureArmed || System.getProperty(PROPERTY) == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            Path dir = Path.of(System.getProperty("arffornia.scene.out", "build/scenes"));
            Files.createDirectories(dir);
            Shot shot = shots.get(next);
            Path file = dir.resolve(shot.frames() > 1 ? String.format("%s_%02d.png", shot.name(), frame) : shot.name() + ".png");
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(file);
            }
            written.add(file.getFileName().toString());
            Arffornia.LOGGER.info("Scene shot wrote {} ({} fps)", file, mc.getFps());
            if (timingFrames) {
                frameTimes.add(frameTimeLine(shot.name()) + RocketSceneHooks.timings(shot.name()));
                Arffornia.LOGGER.info("Scene frame times {}", frameTimes.getLast());
                Files.writeString(dir.resolve("fps.txt"), String.join("\n", frameTimes) + "\n", StandardCharsets.UTF_8);
                timingFrames = false;
                frameNanos.clear();
            }
            captureArmed = false;
            if (++frame < shot.frames()) {
                frameTicks = 0;
                return;
            }
            frame = 0;
            if (mc.screen instanceof AbstractContainerScreen<?>) {
                mc.player.closeContainer();
            }
            if (shot.name().endsWith(JEI_SUFFIX) || ChoiceScene.page(shot).isPresent()) {
                mc.setScreen(null);
            }
            if (++next >= shots.size()) {
                if (!openings.isEmpty()) {
                    Files.writeString(dir.resolve("opening.txt"), String.join("\n", openings) + "\n", StandardCharsets.UTF_8);
                }
                Files.writeString(dir.resolve("shots.txt"), String.join("\n", written) + "\n", StandardCharsets.UTF_8);
                Arffornia.LOGGER.info("Scene run done: {} shots in {}", written.size(), dir);
                Runtime.getRuntime().halt(0);
            }
            startShot(mc, mc.getSingleplayerServer());
        } catch (Exception e) {
            Arffornia.LOGGER.error("Scene shot failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    /** The scene would otherwise pass with no model drawn: the part blocks draw nothing by themselves. */
    private static void requireElevatorRenderer(Minecraft mc) {
        SpaceElevatorBlockEntity probe = new SpaceElevatorBlockEntity(BlockPos.ZERO, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState());
        if (!(mc.getBlockEntityRenderDispatcher().getRenderer(probe) instanceof QuayRenderer)) {
            throw new IllegalStateException("the Space Elevator controller has no QuayRenderer");
        }
        Arffornia.LOGGER.info("Scene check: the Space Elevator controller is drawn by QuayRenderer");
    }

    private static String frameTimeLine(String name) {
        List<Long> sorted = frameNanos.stream().sorted().toList();
        double mean = sorted.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        double median = sorted.get(sorted.size() / 2) / 1e6;
        double p95 = sorted.get((int) (sorted.size() * 0.95)) / 1e6;
        return String.format(Locale.ROOT, "%s frames=%d mean_ms=%.2f median_ms=%.2f p95_ms=%.2f fps=%.1f",
                name, sorted.size(), mean, median, p95, 1000 / mean);
    }

    /** Zone previews and the demo get real terrain from a fixed seed; a zone's placement is so tested where a server would place it. */
    private static void createWorld(Minecraft mc, String scene) {
        boolean isDemo = scene.equals(RocketDemo.SCENE) || scene.equals(FarLaunchScene.NAME), terrain = isDemo || scene.startsWith(ZONE_PREFIX);
        long seed = isDemo ? RocketDemo.SEED : terrain ? Long.getLong("arffornia.scene.seed", ZONE_SEED) : 0L;
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, !isDemo,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(seed, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(terrain ? WorldPresets.NORMAL : WorldPresets.FLAT)
                        .value().createWorldDimensions(),
                mc.screen);
    }

    private static void startShot(Minecraft mc, IntegratedServer server) {
        Shot shot = shots.get(next);
        ticks = 0;
        mc.options.hideGui = !shot.gui();
        mc.options.setCameraType(shot.name().startsWith(CosmeticsScene.SELF) ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
        ClientConfig.OTHERS_COSMETICS.set(!shot.name().equals(CosmeticsScene.OTHERS_HIDDEN));
        RocketSceneHooks.prepare(shot.name());
        if (shot.name().startsWith("smelter_screen_")) {
            Matcher scale = Pattern.compile("_gs(\\d)").matcher(shot.name());
            int guiScale = scale.find() ? Integer.parseInt(scale.group(1)) : 2;
            setGuiScale(mc, guiScale);
            Matcher entry = ENTRY.matcher(shot.name());
            boolean plays = entry.find();
            MachineMotion.forcedArrival = plays;
            SmelterScreen.forcedOpenMillis = !plays ? null : entry.group(1) != null ? Float.parseFloat(entry.group(1)) : 0F;
        }
        ChoiceScene.page(shot).ifPresent(page -> setGuiScale(mc, page.guiScale()));
        mc.gui.getChat().clearMessages(false);
        if (System.getProperty(PROPERTY).equals("guide_labels")) {
            setGuiScale(mc, 3);
            MultiblockHologram.pin(GuideLabelsScene.trigger(shot));
            mc.player.getInventory().selected = GuideLabelsScene.slot(shot);
        }
        if (System.getProperty(PROPERTY).equals(MachineLifeScene.SCENE)) {
            setGuiScale(mc, 3);
            MultiblockHologram.pin(MachineLifeScene.signed(shot));
        }
        ElevatorPreview.pin(SceneBuilder.elevatorPreviewSite(shot).orElse(null), Direction.NORTH);
        server.execute(() -> {
            shot.setup().accept(server);
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            float[] rotation = rotation(shot);
            player.teleportTo(TutorialDimension.isIn(player) ? player.serverLevel() : server.overworld(), shot.eye().x, shot.eye().y - player.getEyeHeight(), shot.eye().z, rotation[0], rotation[1]);
            if (!shot.name().endsWith(Shot.OPENING_SUFFIX)) {
                shot.openMenu().ifPresent(pos -> openMenu(server, pos));
            }
        });
        aim(mc, shot);
    }

    private static void openMenu(IntegratedServer server, BlockPos pos) {
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        if (server.overworld().getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            machine.openMenu(player);
        } else if (server.overworld().getBlockEntity(pos) instanceof SpaceElevatorBlockEntity elevator) {
            ElevatorGoal goal = ElevatorGoal.target(elevator.getCachedMilestoneDetails());
            player.openMenu(elevator, buf -> SpaceElevatorMenu.writeOpenData(buf, pos, goal));
        }
    }

    private static void timeOpening(long nanos) {
        openingNanos.add(nanos);
        boolean isOpen = Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>;
        if (!isOpen) {
            // keep only the frame in which the screen appears
            openingNanos.clear();
        } else if (openingNanos.size() == OPENING_FRAMES) {
            openings.add(shots.get(next).name() + " ms=" + openingNanos.stream().map(time -> String.format(Locale.ROOT, "%.1f", time / 1e6)).toList());
            openingNanos.clear();
            timingOpening = false;
        }
    }

    private static void setGuiScale(Minecraft mc, int guiScale) {
        if (mc.options.guiScale().get() != guiScale) {
            mc.options.guiScale().set(guiScale);
            mc.resizeDisplay();
        }
    }

    /** Pins the client camera every tick, so nothing (mouse, interpolation) drifts it between frames. */
    private static void aim(Minecraft mc, Shot shot) {
        if (mc.player == null) {
            return;
        }
        float[] rotation = rotation(shot);
        Vec3 feet = shot.eye().subtract(0, mc.player.getEyeHeight(), 0);
        mc.player.setPos(feet);
        mc.player.setOldPosAndRot();
        mc.player.setDeltaMovement(Vec3.ZERO);
        mc.player.setYRot(rotation[0]);
        mc.player.setXRot(rotation[1]);
        mc.player.yRotO = rotation[0];
        mc.player.xRotO = rotation[1];
        mc.player.setYHeadRot(rotation[0]);
    }

    private static float[] rotation(Shot shot) {
        Vec3 d = shot.target().subtract(shot.eye());
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        return new float[] {yaw, pitch};
    }
}
