package fr.thegostsniperfr.arffornia.client.launch;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.config.ClientConfig.LaunchShow;
import fr.thegostsniperfr.arffornia.launch.LaunchBearing;
import fr.thegostsniperfr.arffornia.launch.LaunchLook;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket.Flight;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Live launches in the sky, client-only: one packet, then every frame is computed from the launch's age. They are drawn
 * right after the vanilla sky and before the terrain, on a sphere around the camera: hills, trees and clouds hide them as
 * they should, the render distance does not matter, and no depth buffer, entity or particle is needed. A shader pack
 * paints its own sky later, so with one they are drawn after the terrain instead, against the depth buffer.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class SkyLaunches {
    private static final ResourceLocation PUFFS = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/environment/launch_puffs.png");
    private static final double GAP_SECONDS = 2.5;
    /** Inside the smallest far plane (4 chunks of render distance or fewer draw no sky). */
    private static final double SKY_RADIUS = 60;
    private static final BooleanSupplier SHADER_PACK = ShaderPacks.inUse();

    private static final class Active {
        final LaunchLook look;
        final Flight flight;
        final double seed;
        final double startTick;
        boolean sounded;

        Active(LaunchLook look, Flight flight, double startTick) {
            this.look = look;
            this.flight = flight;
            this.startTick = startTick;
            this.seed = Math.floorMod(flight.team().getString().hashCode(), 1000) / 100.0;
        }

        double seconds(ClientLevel level, float partialTick) {
            return pinnedSeconds >= 0 ? pinnedSeconds : (level.getGameTime() - startTick + partialTick) / 20;
        }
    }

    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final SkyBrush BRUSH = new SkyBrush();
    private static final SkyLight LIGHT = new SkyLight();
    private static ClientLevel shownIn;
    private static double pinnedSeconds = -1;

    private SkyLaunches() {
    }

    public static void show(ClientboundLiveLaunchPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        LaunchShow show = ClientConfig.LAUNCH_SHOW.get();
        if (mc.level == null || show == LaunchShow.OFF || packet.flights().isEmpty()) {
            return;
        }
        LaunchCard.show(packet);
        List<Flight> inSky = show == LaunchShow.CARD ? List.of()
                : packet.flights().stream().filter(flight -> flight.bearing().isPresent() || flight.elevator().isPresent()).toList();
        if (inSky.isEmpty()) {
            LaunchSound.play(packet.look(), null);
            return;
        }
        if (mc.level != shownIn) {
            ACTIVE.clear();
            shownIn = mc.level;
        }
        for (int i = 0; i < inSky.size(); i++) {
            ACTIVE.add(new Active(packet.look(), inSky.get(i), mc.level.getGameTime() + i * GAP_SECONDS * 20));
        }
    }

    /** Dev screenshots: shows this one launch, stopped at that age. */
    public static void pin(LaunchLook look, Flight flight, double seconds) {
        ACTIVE.clear();
        shownIn = Minecraft.getInstance().level;
        pinnedSeconds = seconds;
        Active active = new Active(look, flight, 0);
        active.sounded = true;
        ACTIVE.add(active);
    }

    static boolean isPinned() {
        return pinnedSeconds >= 0;
    }

    public static void unpin() {
        ACTIVE.clear();
        pinnedSeconds = -1;
    }

    /** Horizontal direction to a flight, or empty when it shows nowhere in this player's sky. */
    static Optional<Vec3> direction(Flight flight, Vec3 from) {
        if (flight.elevator().isPresent()) {
            Vec3 to = Vec3.atCenterOf(flight.elevator().get()).subtract(from);
            return Optional.of(new Vec3(to.x, 0, to.z).normalize());
        }
        return flight.bearing().map(step -> new Vec3(Math.sin(LaunchBearing.radians(step)), 0, -Math.cos(LaunchBearing.radians(step))));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LaunchCard.tick(mc);
        if (ACTIVE.isEmpty()) {
            return;
        }
        if (mc.level == null || mc.level != shownIn) {
            ACTIVE.clear();
            return;
        }
        if (pinnedSeconds >= 0) {
            return;
        }
        ACTIVE.removeIf(active -> active.seconds(mc.level, 0) > LaunchMotion.lifeSeconds(active.look));
        for (Active active : ACTIVE) {
            if (!active.sounded && active.seconds(mc.level, 0) >= 0) {
                active.sounded = true;
                LaunchSound.play(active.look, direction(active.flight, mc.gameRenderer.getMainCamera().getPosition()).orElse(null));
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        boolean shaderPack = SHADER_PACK.getAsBoolean();
        if (event.getStage() != (shaderPack ? RenderLevelStageEvent.Stage.AFTER_PARTICLES : RenderLevelStageEvent.Stage.AFTER_SKY)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Camera camera = event.getCamera();
        if (mc.level == null || mc.level != shownIn || !seesSky(mc, camera)) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        boolean reduced = ClientConfig.LAUNCH_SHOW.get() == LaunchShow.REDUCED || mc.options.particles().get() == ParticleStatus.MINIMAL;
        LIGHT.read(mc.level, partialTick, BRUSH);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity().mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        double radius = SKY_RADIUS;
        if (shaderPack) {
            RenderSystem.enableDepthTest();
            radius = mc.gameRenderer.getRenderDistance() * 2.5;
        } else {
            RenderSystem.disableDepthTest();
        }
        for (Active active : ACTIVE) {
            double t = active.seconds(mc.level, partialTick);
            if (t >= 0 && place(mc.level, active.flight, camera.getPosition(), radius)) {
                draw(active, t, reduced);
            }
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static boolean seesSky(Minecraft mc, Camera camera) {
        return camera.getFluidInCamera() == FogType.NONE && mc.player != null
                && !mc.player.hasEffect(MobEffects.BLINDNESS) && !mc.player.hasEffect(MobEffects.DARKNESS);
    }

    private static boolean place(ClientLevel level, Flight flight, Vec3 camera, double radius) {
        if (flight.elevator().isPresent()) {
            BlockPos at = flight.elevator().get();
            boolean built = level.getBlockEntity(at) instanceof SpaceElevatorBlockEntity elevator && elevator.isPowered();
            BRUSH.place(at.getX() + 0.5 - camera.x, at.getY() + (built ? ElevatorLayout.HEIGHT : 1) - camera.y, at.getZ() + 0.5 - camera.z, radius);
            return true;
        }
        Optional<Vec3> direction = direction(flight, camera);
        direction.ifPresent(to -> BRUSH.place(to.x * LaunchMotion.FAR_DISTANCE, -8, to.z * LaunchMotion.FAR_DISTANCE, radius));
        return direction.isPresent();
    }

    private static void draw(Active active, double t, boolean reduced) {
        if (active.look == LaunchLook.CAPSULE) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, PUFFS);
            BufferBuilder puffs = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            BRUSH.begin(puffs);
            CapsuleLook.vapour(BRUSH, LIGHT, t, active.seed, reduced);
            upload(puffs);
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder solid = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        BRUSH.begin(solid);
        switch (active.look) {
            case CAPSULE -> CapsuleLook.hull(BRUSH, LIGHT, t);
            case CABLE -> CableLook.draw(BRUSH, LIGHT, t, reduced);
            case STREAK -> StreakLook.draw(BRUSH, LIGHT, t, reduced);
        }
        upload(solid);
    }

    private static void upload(BufferBuilder buffer) {
        MeshData mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
