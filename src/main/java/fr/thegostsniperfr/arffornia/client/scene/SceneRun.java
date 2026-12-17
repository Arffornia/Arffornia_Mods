package fr.thegostsniperfr.arffornia.client.scene;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.jei.AcceleratorRecipeCategory;
import fr.thegostsniperfr.arffornia.client.jei.ArfforniaJeiPlugin;
import fr.thegostsniperfr.arffornia.client.screen.cutaway.CutawayScreen;
import fr.thegostsniperfr.arffornia.client.screen.cutaway.CutawayScreens;
import fr.thegostsniperfr.arffornia.client.screen.cutaway.CutawayStats;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.multiblock.ElevatorPreview;
import fr.thegostsniperfr.arffornia.client.multiblock.SpaceElevatorRenderer;
import net.minecraft.core.BlockPos;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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

    private enum Phase { TITLE, LOADING, SHOOTING }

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
    private static final List<Long> renderNanos = new ArrayList<>();
    private static final List<Long> frameAllocs = new ArrayList<>();
    private static long preNanos;
    private static long preAlloc;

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

    private static void tick(Minecraft mc, String scene) throws Exception {
        if (startedAt == 0) {
            startedAt = Util.getMillis();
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
                if (captureArmed || ticks < MIN_SHOT_TICKS || !mc.levelRenderer.hasRenderedAllSections()) {
                    return;
                }
                if (shot.openMenu().isPresent() && !(mc.screen instanceof AbstractContainerScreen<?>)) {
                    return;
                }
                if (shot.name().endsWith(JEI_SUFFIX) && mc.screen == null && ArfforniaJeiPlugin.RUNTIME != null) {
                    ArfforniaJeiPlugin.RUNTIME.getRecipesGui().showTypes(List.of(AcceleratorRecipeCategory.TYPE));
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
                        CutawayStats.reset();
                        renderNanos.clear();
                        frameAllocs.clear();
                    }
                    timingFrames = true;
                    CutawayStats.recording = true;
                    return;
                }
                armOpening(shot);
                captureArmed = true;
            }
        }
    }

    /** SPIKE: the cutaway opening is shot at a forced time, 33 ms per frame, so the GIF plays at its real speed. */
    private static void armOpening(Shot shot) {
        if (shot.name().endsWith("_open")) {
            CutawayScreen.forcedOpenMillis = frame * 33.0F;
        }
    }

    @SubscribeEvent
    public static void onFramePre(RenderFrameEvent.Pre event) {
        if (!active()) {
            return;
        }
        preNanos = System.nanoTime();
        preAlloc = CutawayStats.allocatedBytes();
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        if (timingFrames && lastFrameNanos != 0 && frameNanos.size() < FPS_FRAMES) {
            frameNanos.add(now - lastFrameNanos);
            renderNanos.add(now - preNanos);
            frameAllocs.add(CutawayStats.allocatedBytes() - preAlloc);
            CutawayStats.recording = frameNanos.size() < FPS_FRAMES;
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
                frameTimes.add(frameTimeLine(shot.name()));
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
            if (shot.name().endsWith(JEI_SUFFIX)) {
                mc.setScreen(null);
            }
            if (++next >= shots.size()) {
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
        if (!(mc.getBlockEntityRenderDispatcher().getRenderer(probe) instanceof SpaceElevatorRenderer)) {
            throw new IllegalStateException("the Space Elevator controller has no SpaceElevatorRenderer");
        }
        Arffornia.LOGGER.info("Scene check: the Space Elevator controller is drawn by SpaceElevatorRenderer");
    }

    private static String frameTimeLine(String name) {
        List<Long> sorted = frameNanos.stream().sorted().toList();
        double mean = sorted.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        double median = sorted.get(sorted.size() / 2) / 1e6;
        double p95 = sorted.get((int) (sorted.size() * 0.95)) / 1e6;
        List<Long> render = renderNanos.stream().sorted().toList();
        List<Long> alloc = frameAllocs.stream().sorted().toList();
        Minecraft mc = Minecraft.getInstance();
        return String.format(java.util.Locale.ROOT, "%s frames=%d mean_ms=%.2f median_ms=%.2f p95_ms=%.2f fps=%.1f render_median_ms=%.2f render_p95_ms=%.2f frame_alloc_median_kb=%.1f window=%dx%d gui_scale=%d screen=%s",
                name, sorted.size(), mean, median, p95, 1000 / mean, render.get(render.size() / 2) / 1e6, render.get((int) (render.size() * 0.95)) / 1e6,
                alloc.get(alloc.size() / 2) / 1024.0, mc.getWindow().getWidth(), mc.getWindow().getHeight(), (int) mc.getWindow().getGuiScale(),
                mc.screen == null ? "none" : mc.screen.getClass().getSimpleName()) + CutawayStats.drain();
    }

    /** Zone previews get real terrain from a fixed seed, so placement is tested where a server would place it. */
    private static void createWorld(Minecraft mc, String scene) {
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        boolean terrain = scene.startsWith(ZONE_PREFIX);
        long seed = terrain ? Long.getLong("arffornia.scene.seed", ZONE_SEED) : 0L;
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(seed, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(terrain ? WorldPresets.NORMAL : WorldPresets.FLAT)
                        .value().createWorldDimensions(),
                mc.screen);
    }

    private static void startShot(Minecraft mc, IntegratedServer server) {
        Shot shot = shots.get(next);
        ticks = 0;
        mc.options.hideGui = !shot.gui();
        if (shot.name().startsWith("cutaway_")) {
            int guiScale = shot.name().contains("_gs4") ? 4 : 2;
            if (mc.options.guiScale().get() != guiScale) {
                mc.options.guiScale().set(guiScale);
                mc.resizeDisplay();
            }
            CutawayScreens.enabled = shot.name().contains("_cut");
            CutawayScreen.forcedOpenMillis = null;
            CutawayScreen.restoreBones = !shot.name().contains("_leak");
        }
        mc.gui.getChat().clearMessages(false);
        ElevatorPreview.pin(SceneBuilder.elevatorPreviewSite(shot).orElse(null), Direction.NORTH);
        server.execute(() -> {
            shot.setup().accept(server);
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            float[] rotation = rotation(shot);
            player.teleportTo(server.overworld(), shot.eye().x, shot.eye().y - player.getEyeHeight(), shot.eye().z, rotation[0], rotation[1]);
            shot.openMenu().ifPresent(pos -> {
                if (server.overworld().getBlockEntity(pos) instanceof MachineBlockEntity machine) {
                    machine.openMenu(player);
                } else if (server.overworld().getBlockEntity(pos) instanceof SpaceElevatorBlockEntity elevator) {
                    String details = new com.google.gson.Gson().toJson(elevator.getCachedMilestoneDetails());
                    player.openMenu(elevator, buf -> {
                        buf.writeBlockPos(pos);
                        buf.writeUtf(details);
                        buf.writeBoolean(false);
                    });
                }
            });
        });
        aim(mc, shot);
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
