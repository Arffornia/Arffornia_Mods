package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.rocket.ClearShot;
import fr.thegostsniperfr.arffornia.rocket.LevelLand;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Set;

/**
 * The guided view: it reads the show's clock and never drives it. It starts by itself only for the player who pressed
 * Launch; one key joins it from wherever the player stands and leaves it at once, as many times as wanted.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
final class RocketCamera {
    /** With Control, because every letter alone already does something in the pack; K alone is Iris's shader switch. */
    static final KeyMapping KEY = new KeyMapping("key.arffornia.rocket_camera", KeyConflictContext.IN_GAME, KeyModifier.CONTROL, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K, "key.category.arffornia");
    private static final double OFFER_WITHIN = 200;
    private static final float JOIN_SECONDS = 1;
    /** The server may first have to hand the goal in to the website. */
    private static final long LAUNCH_ANSWER_MS = 10_000;
    private static final int BOSS_BAR_HEIGHT = 5;
    /** In the tour the next step waits: the view it opened ends once the rocket is out of sight, not with the flight. */
    private static final double TOUR_WATCHES = 2;
    /**
     * The game hides its hearts and food by itself, as the camera is not the player. The experience bar, and what AppleSkin
     * and Farmer's Delight draw over the hearts and the food, look at the player and would float alone.
     */
    private static final Set<ResourceLocation> HIDDEN_LAYERS = Set.of(VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL,
            ResourceLocation.fromNamespaceAndPath("appleskin", "exhaustion_level"), ResourceLocation.fromNamespaceAndPath("appleskin", "saturation_level"),
            ResourceLocation.fromNamespaceAndPath("appleskin", "hunger_restored"), ResourceLocation.fromNamespaceAndPath("appleskin", "health_restored"),
            ResourceLocation.fromNamespaceAndPath("farmersdelight", "nourishment"), ResourceLocation.fromNamespaceAndPath("farmersdelight", "comfort"));

    private static final RocketFilm film = new RocketFilm();
    private static ClearShot shot = new ClearShot();
    @Nullable
    private static Entity eye;
    /** The flight watched; another rocket leaving nearby does not pull the view away. */
    @Nullable
    private static RocketView watched;
    private static long joinedAt;
    private static long awaitsLaunchUntil;
    /** A press meant to leave the view just as it ended by itself must not open it again. */
    private static final long ENDED_MS = 1000;
    private static long endedAt = -ENDED_MS;
    /** The view opened by itself, on the player's own launch. */
    private static boolean isOwnLaunch;
    private static Vec3 joinedFrom = Vec3.ZERO;
    /** The view glides from the player's eyes to its first place, unless the ground is on the way. */
    private static boolean isGliding;
    private static float joinedYaw;
    private static float joinedPitch;
    private static float fov;
    /** How much of the picture the strip is taken to cover: it follows the strip without its jumps. */
    private static float clearedTop;
    private static long lastFrame;

    private RocketCamera() {
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        private Setup() {
        }

        @SubscribeEvent
        static void onKeys(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }

        @SubscribeEvent
        static void onLayers(RegisterGuiLayersEvent event) {
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "rocket_camera"), (graphics, delta) -> strip(graphics));
        }
    }

    /** The benchmark or a film holds the view: no glide, and no leaving between flights. */
    private static boolean scripted() {
        return RocketBench.running() || RocketFilmRun.running();
    }

    static boolean active() {
        return eye != null;
    }

    static void joinNextLaunch() {
        awaitsLaunchUntil = Util.getMillis() + LAUNCH_ANSWER_MS;
    }

    static void join() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || eye != null) {
            return;
        }
        watched = RocketClient.nearestLaunch() != null ? RocketClient.nearestLaunch() : RocketClient.nearest(false);
        if (watched == null) {
            return;
        }
        joinedFrom = mc.gameRenderer.getMainCamera().getPosition();
        joinedYaw = mc.gameRenderer.getMainCamera().getYRot();
        joinedPitch = mc.gameRenderer.getMainCamera().getXRot();
        joinedAt = lastFrame = System.nanoTime();
        isGliding = !scripted();
        shot = new ClearShot();
        clearedTop = 0;
        eye = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, mc.level);
        eye.setPos(joinedFrom);
        mc.setCameraEntity(eye);
    }

    static void leave() {
        if (eye == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.getCameraEntity() == eye) {
            mc.setCameraEntity(mc.player);
        }
        eye = null;
        watched = null;
    }

    /** Called once per frame, after the pose of the frame is known. */
    static void frame() {
        if (eye == null) {
            return;
        }
        if (Minecraft.getInstance().getCameraEntity() != eye) {
            eye = null;
            return;
        }
        film.at(watched.timing, watched.seconds, watched.pose, RocketClient.clock());
        Vec3 to = watched.toWorld(film.x, film.y, film.z);
        Vec3 look = watched.toWorld(film.lookX, film.lookY, film.lookZ);
        ClearShot.Land land = land();
        if (!scripted()) {
            to = shot.from(land, to, look);
            if (to == null) {
                // Better the player's own eyes than a picture of dirt.
                leave();
                return;
            }
        }
        double dx = look.x - to.x, dy = look.y - to.y, dz = look.z - to.z;
        float yaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        long now = System.nanoTime();
        clearedTop += (LaunchStrip.covers() - clearedTop) * Math.min(1, (now - lastFrame) / 1e9F * 2);
        lastFrame = now;
        pitch -= tiltBelow(clearedTop, film.fov);
        float u = Math.min(1, (System.nanoTime() - joinedAt) / 1e9F / JOIN_SECONDS);
        u = u * u * (3 - 2 * u);
        Vec3 onTheWay = joinedFrom.lerp(to, u);
        isGliding = isGliding && u < 1 && ClearShot.isOpen(land, onTheWay) && ClearShot.isClear(land, onTheWay, to);
        if (!isGliding) {
            u = 1;
            onTheWay = to;
        }
        place(onTheWay,
                Mth.rotLerp(u, joinedYaw, yaw), Mth.lerp(u, joinedPitch, pitch));
        fov = (float) film.fov;
    }

    private static ClearShot.Land land() {
        ClientLevel level = Minecraft.getInstance().level;
        return new LevelLand(level, (x, z) -> level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null);
    }

    /** How many degrees up the view turns for its subject to be in the middle of what is free under the strip. */
    static float tiltBelow(double covered, double fov) {
        return (float) Math.toDegrees(Math.atan(covered * Math.tan(Math.toRadians(fov) / 2)));
    }

    private static void place(Vec3 at, float yaw, float pitch) {
        eye.setPos(at);
        eye.setYRot(yaw);
        eye.setXRot(pitch);
        eye.setOldPosAndRot();
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean pressed = false;
        while (KEY.consumeClick()) {
            pressed = eye != null || Util.getMillis() - endedAt > ENDED_MS;
        }
        boolean hasLaunched = Util.getMillis() < awaitsLaunchUntil && mc.screen == null && offered(mc);
        if (pressed || hasLaunched) {
            awaitsLaunchUntil = 0;
            isOwnLaunch = hasLaunched && !pressed;
        }
        if (pressed) {
            toggle();
        } else if (hasLaunched) {
            join();
        } else if (eye != null && (!RocketClient.sites().contains(watched) || !scripted() && !watched.launching() || mc.player == null || mc.player.isDeadOrDying() || mc.player.hurtTime > 0 || isTourDoneWatching())) {
            endedAt = Util.getMillis();
            leave();
        }
    }

    private static boolean isTourDoneWatching() {
        return isOwnLaunch && TutorialClient.INSTANCE.isInPlot() && watched.seconds > watched.timing.separation + TOUR_WATCHES;
    }

    static void toggle() {
        if (eye != null) {
            leave();
        } else if (offered(Minecraft.getInstance())) {
            join();
        }
    }

    private static boolean offered(Minecraft mc) {
        return offer(mc) != null;
    }

    private static void strip(GuiGraphics graphics) {
        LaunchStrip.render(graphics, scripted() ? null : eye != null ? watched : offer(Minecraft.getInstance()), eye != null);
    }

    @SubscribeEvent
    static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        LaunchStrip.clearOfBossBar(event.getY() + BOSS_BAR_HEIGHT);
    }

    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        if (eye != null && event.usedConfiguredFov()) {
            event.setFOV(fov);
        }
    }

    @SubscribeEvent
    static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (hides(event.getName(), active())) {
            event.setCanceled(true);
        }
    }

    static boolean hides(ResourceLocation layer, boolean isFollowing) {
        return isFollowing && HIDDEN_LAYERS.contains(layer);
    }

    @SubscribeEvent
    static void onHand(RenderHandEvent event) {
        if (eye != null) {
            event.setCanceled(true);
        }
    }

    @Nullable
    private static RocketView offer(Minecraft mc) {
        RocketView flight = RocketClient.nearestLaunch();
        return flight != null && mc.player != null && mc.player.position().distanceTo(flight.centre) < OFFER_WITHIN ? flight : null;
    }
}
