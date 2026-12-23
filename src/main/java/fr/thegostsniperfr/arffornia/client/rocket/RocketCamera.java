package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The guided view: it reads the show's clock and never drives it. Never starts by itself; one key joins it from
 * wherever the player stands and leaves it at once, as many times as wanted, while the flight goes on.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
final class RocketCamera {
    /** With Control, because every letter alone already does something in the pack; K alone is Iris's shader switch. */
    static final KeyMapping KEY = new KeyMapping("key.arffornia.rocket_camera", KeyConflictContext.IN_GAME, KeyModifier.CONTROL, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K, "key.category.arffornia");
    private static final double OFFER_WITHIN = 200;
    private static final float JOIN_SECONDS = 1;

    private static final RocketFilm film = new RocketFilm();
    @Nullable
    private static Entity eye;
    private static long joinedAt;
    private static Vec3 joinedFrom = Vec3.ZERO;
    private static float joinedYaw;
    private static float joinedPitch;
    private static float fov;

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
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "rocket_camera"), (graphics, delta) -> hint(graphics));
        }
    }

    static boolean active() {
        return eye != null;
    }

    static void join() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || eye != null) {
            return;
        }
        joinedFrom = mc.gameRenderer.getMainCamera().getPosition();
        joinedYaw = mc.gameRenderer.getMainCamera().getYRot();
        joinedPitch = mc.gameRenderer.getMainCamera().getXRot();
        joinedAt = System.nanoTime();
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
    }

    /** Called once per frame, after the pose of the frame is known. */
    static void frame(RocketShow show) {
        if (eye == null) {
            return;
        }
        if (Minecraft.getInstance().getCameraEntity() != eye) {
            eye = null;
            return;
        }
        film.at(show.size().grade(), RocketClient.seconds(), RocketRenderer.pose(), RocketClient.clock());
        Vec3 base = RocketClient.base(show);
        double dx = film.lookX - film.x, dy = film.lookY - film.y, dz = film.lookZ - film.z;
        float yaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        float u = RocketBench.running() ? 1 : Math.min(1, (System.nanoTime() - joinedAt) / 1e9F / JOIN_SECONDS);
        u = u * u * (3 - 2 * u);
        place(new Vec3(Mth.lerp(u, joinedFrom.x, base.x + film.x), Mth.lerp(u, joinedFrom.y, base.y + film.y), Mth.lerp(u, joinedFrom.z, base.z + film.z)),
                Mth.rotLerp(u, joinedYaw, yaw), Mth.lerp(u, joinedPitch, pitch));
        fov = (float) film.fov;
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
            pressed = true;
        }
        if (pressed) {
            toggle();
        } else if (eye != null && (RocketClient.current() == null || mc.player == null || mc.player.isDeadOrDying() || mc.player.hurtTime > 0)) {
            leave();
        }
    }

    static void toggle() {
        if (eye != null) {
            leave();
        } else if (offered(Minecraft.getInstance())) {
            join();
        }
    }

    private static boolean offered(Minecraft mc) {
        RocketShow show = RocketClient.current();
        return show != null && mc.player != null && RocketClient.flying() && mc.player.position().distanceTo(RocketClient.base(show)) < OFFER_WITHIN;
    }

    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        if (eye != null && event.usedConfiguredFov()) {
            event.setFOV(fov);
        }
    }

    @SubscribeEvent
    static void onHand(RenderHandEvent event) {
        if (eye != null) {
            event.setCanceled(true);
        }
    }

    private static void hint(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || RocketBench.running() || eye == null && !offered(mc)) {
            return;
        }
        Component line = Component.translatable(eye != null ? "gui.arffornia.rocket.camera.leave" : "gui.arffornia.rocket.camera.join", KEY.getTranslatedKeyMessage());
        int width = mc.font.width(line), x = (graphics.guiWidth() - width) / 2, y = graphics.guiHeight() - 72;
        graphics.fill(x - 5, y - 4, x + width + 5, y + 12, 0xB0101418);
        graphics.drawString(mc.font, line, x, y, 0xFFE8EEF0, false);
    }
}
