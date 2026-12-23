package fr.thegostsniperfr.arffornia.client.scene;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.jei.AcceleratorRecipeCategory;
import fr.thegostsniperfr.arffornia.client.jei.ArfforniaJeiPlugin;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.client.star.GpuTimer;
import fr.thegostsniperfr.arffornia.client.star.StarRenderer;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.multiblock.ElevatorPreview;
import fr.thegostsniperfr.arffornia.client.multiblock.SpaceElevatorRenderer;
import net.minecraft.core.BlockPos;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
    private static final int FPS_FRAMES = 600;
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
                if (scene.startsWith("star:")) {
                    star(mc, shot);
                }
                ticks++;
                if (frame > 0) {
                    if (!captureArmed && ++frameTicks >= Shot.FRAME_TICKS) {
                        frameTicks = 0;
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
                if (shot.name().endsWith(Shot.FPS_SUFFIX) && frameNanos.size() < framesToTime(shot)) {
                    timingFrames = true;
                    return;
                }
                captureArmed = true;
            }
        }
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        if (timingFrames && lastFrameNanos != 0 && frameNanos.size() < framesToTime(shots.get(next))) {
            frameNanos.add(now - lastFrameNanos);
            if (shots.get(next).name().startsWith(PAIRED)) {
                int variant = frameNanos.size() / PAIR_BLOCK % 3;
                StarRenderer.enabled = variant != 0;
                StarRenderer.still = variant == 2;
                StarRenderer.fixedTime = -1;
                GpuTimer.on = false;
            }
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
                if (shot.name().startsWith(PAIRED)) {
                    frameTimes.add(pairedLine());
                }
                frameTimes.add(frameTimeLine(shot.name()) + " trace{" + StarRenderer.TRACE_TIMER.take() + "} quad{" + StarRenderer.QUAD_TIMER.take() + "}");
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

    private static final String PAIRED = "paired";
    private static final int PAIR_BLOCK = 40;
    private static final int PAIR_SKIP = 6;

    private static int framesToTime(Shot shot) {
        return shot.name().startsWith(PAIRED) ? PAIR_BLOCK * 3 * 100 : FPS_FRAMES;
    }

    /** Star off, on and kept still by turns every few frames, so a busy machine weighs the same on all three. */
    private static String pairedLine() {
        StringBuilder line = new StringBuilder("paired");
        for (int variant = 0; variant < 3; variant++) {
            List<Long> kept = new ArrayList<>();
            for (int i = 0; i < frameNanos.size(); i++) {
                if (i / PAIR_BLOCK % 3 == variant && i % PAIR_BLOCK >= PAIR_SKIP) {
                    kept.add(frameNanos.get(i));
                }
            }
            kept.sort(null);
            double mean = kept.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
            line.append(String.format(java.util.Locale.ROOT, " %s{n=%d mean=%.3f p10=%.3f p50=%.3f p90=%.3f}", List.of("off", "on", "still").get(variant),
                    kept.size(), mean, kept.get(kept.size() / 10) / 1e6, kept.get(kept.size() / 2) / 1e6, kept.get(kept.size() * 9 / 10) / 1e6));
        }
        return line.toString();
    }

    private static void star(Minecraft mc, Shot shot) {
        if (shot.name().startsWith(PAIRED)) {
            return;
        }
        StarRenderer.enabled = !shot.name().contains("_off");
        StarRenderer.still = shot.name().contains("_still");
        GpuTimer.on = shot.name().contains("_timed");
        StarRenderer.fixedTime = shot.name().endsWith(Shot.FPS_SUFFIX) ? -1 : 40 + frame * 0.5F;
        StarRenderer.fixedFlash = shot.name().endsWith("_lift") ? Math.max(0, 1 - frame / 45F) : 0;
        boolean scope = shot.name().endsWith("_scope");
        if (scope && !mc.player.getMainHandItem().is(Items.SPYGLASS)) {
            mc.player.getInventory().setItem(mc.player.getInventory().selected, new ItemStack(Items.SPYGLASS));
            mc.getSingleplayerServer().execute(() -> {
                ServerPlayer player = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                player.getInventory().setItem(player.getInventory().selected, new ItemStack(Items.SPYGLASS));
            });
        }
        mc.options.keyUse.setDown(scope);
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
        return String.format(java.util.Locale.ROOT, "%s frames=%d mean_ms=%.2f median_ms=%.2f p95_ms=%.2f fps=%.1f",
                name, sorted.size(), mean, median, p95, 1000 / mean);
    }

    /** Zone previews get real terrain from a fixed seed, so placement is tested where a server would place it. */
    private static void createWorld(Minecraft mc, String scene) {
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        boolean terrain = scene.startsWith(ZONE_PREFIX) || scene.startsWith("star:");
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
                    ElevatorGoal goal = ElevatorGoal.target(elevator.getCachedMilestoneDetails());
                    player.openMenu(elevator, buf -> SpaceElevatorMenu.writeOpenData(buf, pos, goal));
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
