package fr.thegostsniperfr.arffornia.client.star;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundStarPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL33C;

import java.io.IOException;

/**
 * Spike: the star is ray traced into a small texture a few times a second, before the level is drawn, then the sky
 * gets one textured quad like the sun's. So its cost does not depend on the window size, and a shader pack only ever
 * sees a textured quad in the sky.
 */
public final class StarRenderer {
    public static boolean enabled = true;
    /** Measuring only: keeps drawing the last picture without redrawing it. */
    public static boolean still;
    private static final int SIZE = Integer.getInteger("arffornia.star.size", 256);
    private static final int SCOPED_SIZE = 640;
    private static final long REDRAW_MS = Long.getLong("arffornia.star.redrawMs", 66);
    private static final float DISTANCE = 100;
    private static final float HALF_ANGLE = 30 * Mth.DEG_TO_RAD;
    private static final Vector3f DIRECTION = new Vector3f(0.10F, 0.72F, -1).normalize();
    private static final Vector3f RIGHT = new Vector3f(DIRECTION).cross(0, 1, 0).normalize();
    private static final Vector3f UP = new Vector3f(RIGHT).cross(DIRECTION);
    private static final float ARRIVAL_SECONDS = 20;

    private static ShaderInstance shader;
    /** Frames one redraw is spread over, a strip each, so a weak graphics card never pays for a whole one at once. */
    private static final int STRIPS = Integer.getInteger("arffornia.star.strips", 8);
    private static RenderTarget target;
    private static RenderTarget next;
    private static int strip;
    private static float stripTime;
    private static int pieces;
    private static int teams;
    private static long arrivedAt = Long.MIN_VALUE / 2;
    private static long drawnAt;
    private static boolean dirty;
    /** Set by the screenshot scene, so two runs draw the same instant. */
    public static float fixedTime = -1;
    public static float fixedFlash;
    /** Times one strip, not a whole redraw: a redraw is {@link #STRIPS} of them, of unequal cost. */
    public static final GpuTimer TRACE_TIMER = new GpuTimer();
    public static final GpuTimer QUAD_TIMER = new GpuTimer();

    private StarRenderer() {
    }

    public static void update(ClientboundStarPacket packet) {
        pieces = packet.pieces();
        teams = packet.teams();
        arrivedAt = packet.arrival() ? Util.getMillis() : Long.MIN_VALUE / 2;
        dirty = true;
        LogUtils.getLogger().info("Star state received: {} pieces, {} teams, arrival {}", pieces, teams, packet.arrival());
    }

    /** 0 to 1: how much the star adds to the night's light. */
    public static float nightLight() {
        return enabled ? Mth.square(pieces / 60F) : 0;
    }

    static int pieces() {
        return pieces;
    }

    private static boolean visible(Minecraft mc) {
        return enabled && pieces > 0 && shader != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD;
    }

    private static void trace(Minecraft mc) {
        int size = mc.player != null && mc.player.isScoping() ? SCOPED_SIZE : SIZE;
        long now = Util.getMillis();
        // A spyglass only changes the size: the old picture stays up while the finer one is drawn strip by strip.
        boolean stale = dirty || target == null;
        if (strip == 0) {
            if (!stale && target.width == size && (still || now - drawnAt < REDRAW_MS)) {
                return;
            }
            drawnAt = now;
            stripTime = fixedTime >= 0 ? fixedTime : worldSeconds(mc.level);
            next = sized(next, size);
        }
        dirty = false;
        TRACE_TIMER.begin();
        next.bindWrite(true);
        shader.safeGetUniform("StarTime").set(stripTime);
        shader.safeGetUniform("StarPieces").set((float) pieces);
        shader.safeGetUniform("StarTeams").set((float) teams);
        shader.safeGetUniform("StarSize").set((float) next.width);
        shader.safeGetUniform("StarFlash").set(fixedTime >= 0 ? fixedFlash : Mth.clamp(1 - (now - arrivedAt) / 1000F / ARRIVAL_SECONDS, 0, 1));
        int from = stale ? 0 : strip;
        int to = stale ? STRIPS : strip + 1;
        RenderSystem.enableScissor(0, next.height * from / STRIPS, next.width, next.height * to / STRIPS - next.height * from / STRIPS);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> shader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(-1, -1, 0).setUv(0, 0);
        buffer.addVertex(1, -1, 0).setUv(1, 0);
        buffer.addVertex(1, 1, 0).setUv(1, 1);
        buffer.addVertex(-1, 1, 0).setUv(0, 1);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableScissor();
        mc.getMainRenderTarget().bindWrite(true);
        TRACE_TIMER.end();
        strip = to % STRIPS;
        if (strip == 0) {
            RenderTarget done = next;
            next = target;
            target = done;
        }
    }

    /** The world's own clock, so every player sees the rings at the same angle. */
    private static float worldSeconds(ClientLevel level) {
        return level.getGameTime() % 1_728_000L / 20F;
    }

    private static RenderTarget sized(RenderTarget old, int size) {
        if (old != null && old.width == size) {
            return old;
        }
        if (old != null) {
            old.destroyBuffers();
        }
        RenderTarget fresh = new TextureTarget(size, size, false, Minecraft.ON_OSX);
        fresh.setFilterMode(GL33C.GL_NEAREST);
        return fresh;
    }

    private static void drawInSky(Minecraft mc, Matrix4f view, float partialTick) {
        ClientLevel level = mc.level;
        float strength = strength(level, partialTick);
        if (strength <= 0.01F || target == null) {
            return;
        }
        QUAD_TIMER.begin();
        float half = DISTANCE * (float) Math.tan(HALF_ANGLE);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        // Premultiplied colours: one factor on all four channels lets the sky through, as haze would.
        RenderSystem.setShaderColor(strength, strength, strength, strength);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        corner(buffer, view, -half, -half);
        corner(buffer, view, half, -half);
        corner(buffer, view, half, half);
        corner(buffer, view, -half, half);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        QUAD_TIMER.end();
    }

    private static void corner(BufferBuilder buffer, Matrix4f view, float x, float y) {
        float px = DIRECTION.x * DISTANCE + RIGHT.x * x + UP.x * y;
        float py = DIRECTION.y * DISTANCE + RIGHT.y * x + UP.y * y;
        float pz = DIRECTION.z * DISTANCE + RIGHT.z * x + UP.z * y;
        buffer.addVertex(view, px, py, pz).setUv(x < 0 ? 0 : 1, y < 0 ? 0 : 1);
    }

    private static float strength(ClientLevel level, float partialTick) {
        float day = Mth.clamp(Mth.cos(level.getTimeOfDay(partialTick) * Mth.TWO_PI) * 2 + 0.5F, 0, 1);
        return Mth.lerp(day, 1, 0.66F) * (1 - 0.82F * level.getRainLevel(partialTick)) * (1 - 0.6F * level.getThunderLevel(partialTick));
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        private ModEvents() {
        }

        @SubscribeEvent
        public static void onShaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "star"), DefaultVertexFormat.POSITION_TEX), loaded -> shader = loaded);
        }
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
    public static final class GameEvents {
        private GameEvents() {
        }

        @SubscribeEvent
        public static void onFrame(RenderFrameEvent.Pre event) {
            Minecraft mc = Minecraft.getInstance();
            if (visible(mc)) {
                trace(mc);
            }
        }

        @SubscribeEvent
        public static void onSky(RenderLevelStageEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || !visible(mc)) {
                return;
            }
            if (event.getCamera().getFluidInCamera() != FogType.NONE || mc.player == null
                    || mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS)) {
                return;
            }
            drawInSky(mc, event.getModelViewMatrix(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }
}
