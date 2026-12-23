package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundRocketShowPacket;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.io.IOException;

/**
 * The show on the client: holds the server's record, turns the world clock into a moment once per frame, and draws it.
 * Nothing is simulated, so joining, reloading or lagging needs no special case.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class RocketClient {
    @Nullable
    private static RocketShow show;
    /** A show only this client sees (the benchmark); it hides the server's. */
    @Nullable
    private static RocketShow local;
    private static double smoothTick;
    private static long lastFrame;

    private RocketClient() {
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        private Setup() {
        }

        @SubscribeEvent
        static void onSetup(FMLClientSetupEvent event) {
            ClientboundRocketShowPacket.receiver = received -> show = received.orElse(null);
        }

        @SubscribeEvent
        static void onShaders(RegisterShadersEvent event) throws IOException {
            RocketRenderer.registerShaders(event);
        }
    }

    @Nullable
    static RocketShow current() {
        return local != null ? local : show;
    }

    static void playLocally(@Nullable RocketShow shown) {
        local = shown;
    }

    static double seconds() {
        RocketShow shown = current();
        return shown == null ? 0 : shown.seconds(smoothTick);
    }

    static double clock() {
        return smoothTick / 20;
    }

    static Vec3 base(RocketShow shown) {
        return Vec3.atBottomCenterOf(shown.base());
    }

    static boolean flying() {
        RocketShow shown = current();
        return shown != null && seconds() >= 0 && seconds() < shown.size().grade().end;
    }

    @SubscribeEvent
    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        show = null;
        local = null;
        smoothTick = 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float elapsed = Math.min(1, (now - lastFrame) / 1e9F);
        lastFrame = now;
        RocketBench.frame();
        RocketTimers.beginFrame();
        RocketShow shown = current();
        if (mc.level == null || shown == null) {
            return;
        }
        // The server corrects the world clock once a second; easing hides the small steps, a real jump is taken at once.
        double tick = mc.level.getGameTime() + (double) event.getPartialTick().getGameTimeDeltaPartialTick(false);
        smoothTick += mc.isPaused() ? 0 : elapsed * 20;
        smoothTick = Math.abs(tick - smoothTick) > 10 ? tick : smoothTick + (tick - smoothTick) * Math.min(1, elapsed * 2);
        RocketRenderer.moment(shown.size().grade(), seconds(), shown.fill(), clock());
        RocketQuality.watch(elapsed, flying());
        RocketCamera.frame(shown);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onFrameEnd(RenderFrameEvent.Post event) {
        RocketTimers.endFrame();
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        boolean solid = event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        RocketShow shown = current();
        Minecraft mc = Minecraft.getInstance();
        if (!solid && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || shown == null || mc.level == null || hidden) {
            return;
        }
        RocketMotion.Grade grade = shown.size().grade();
        Matrix4f projection = event.getProjectionMatrix();
        if (solid) {
            RocketRenderer.drawSolid(mc.level, base(shown), event.getCamera().getPosition(), event.getModelViewMatrix(), projection, event.getFrustum(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false), grade, clock());
        } else {
            RocketRenderer.drawGlow(projection, clock(), grade);
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /** Measures the same view without the show. */
    static boolean hidden;
}
