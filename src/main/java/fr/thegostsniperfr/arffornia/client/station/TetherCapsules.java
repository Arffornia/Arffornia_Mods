package fr.thegostsniperfr.arffornia.client.station;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.accelerator.AcceleratorRenderTypes;
import fr.thegostsniperfr.arffornia.client.accelerator.BeamBrush;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.network.ClientboundCapsuleLaunchPacket;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Milestone capsules climbing the station's tether, client-only: one {@link ClientboundCapsuleLaunchPacket} per launch,
 * then everything (climb, trail, sparks, sounds, summit flash, label) comes from {@link CapsuleMotion} and the client
 * clock. At most {@link #DRAWN} capsules are drawn at once, the newest.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class TetherCapsules {
    static final int DRAWN = 3;
    private static final int REMEMBERED = 8;
    private static final float HEIGHT = 1.5F;
    /** Rings of the hull from its foot to its nose: height and radius, in blocks. */
    private static final float[][] PROFILE = {
            {0.00F, 0.12F}, {0.14F, 0.34F}, {0.36F, 0.46F}, {0.62F, 0.48F}, {0.84F, 0.48F},
            {1.08F, 0.43F}, {1.30F, 0.28F}, {1.50F, 0.05F}};
    /** One colour per band between two rings. */
    private static final int[] BANDS = {
            ArfTokens.PLUM_850, ArfTokens.PLUM_700, ArfTokens.PLUM_700, ArfTokens.BRAND_ORANGE,
            ArfTokens.BRAND_TEAL, ArfTokens.PLUM_700, ArfTokens.BRAND_ORANGE};
    /** The window band glows: drawn unshaded. */
    private static final int WINDOW_BAND = 4;
    private static final int SIDES = 10;
    /** The capsule docks under the summit cap; the flash goes off above its deck, where it can be seen from below. */
    private static final float FLASH_ABOVE = 3.5F;
    private static final float[] TEAL = rgb(ArfTokens.BRAND_TEAL);
    private static final float[] WHITE = {1, 1, 1};

    private static final class Capsule {
        final Vec3 launch;
        final double summitY;
        final float[] trail;
        final Component label;
        final long startTick;
        boolean launched;
        boolean flashed;

        Capsule(ClientboundCapsuleLaunchPacket packet, long startTick) {
            this.launch = new Vec3(packet.x(), packet.y(), packet.z());
            this.summitY = packet.summitY();
            this.trail = rgb(trailColour(packet.stage()));
            this.label = packet.label();
            this.startTick = startTick;
        }

        double seconds(ClientLevel level, float partialTick) {
            return (level.getGameTime() - startTick + partialTick) / 20.0;
        }

        double y(double seconds) {
            return launch.y + CapsuleMotion.fraction(seconds) * (summitY - launch.y);
        }
    }

    private static final List<Capsule> FLYING = new ArrayList<>();
    private static ClientLevel flyingIn;

    private TetherCapsules() {
    }

    public static void launch(ClientboundCapsuleLaunchPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        if (level != flyingIn) {
            FLYING.clear();
            flyingIn = level;
        }
        if (FLYING.size() >= REMEMBERED) {
            FLYING.removeFirst();
        }
        FLYING.add(new Capsule(packet, level.getGameTime()));
    }

    /** Stage colours follow the website's tier palette; a test launch (stage 0) is teal. */
    static int trailColour(int stage) {
        if (stage <= 0) {
            return ArfTokens.BRAND_TEAL;
        }
        if (stage <= 2) {
            return ArfTokens.TIER_0;
        }
        if (stage <= 4) {
            return ArfTokens.TIER_3;
        }
        if (stage <= 6) {
            return ArfTokens.TIER_5;
        }
        if (stage == 7) {
            return ArfTokens.TIER_7;
        }
        return stage == 8 ? ArfTokens.TIER_8 : ArfTokens.TIER_9;
    }

    private static List<Capsule> drawn() {
        int from = Math.max(0, FLYING.size() - DRAWN);
        return FLYING.subList(from, FLYING.size());
    }

    // ---- once per tick: sounds and particles -------------------------------------------------------------------------

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level != flyingIn) {
            FLYING.clear();
            flyingIn = level;
            return;
        }
        FLYING.removeIf(capsule -> capsule.seconds(level, 0) > CapsuleMotion.LIFE_SECONDS);
        float detail = detail(mc);
        RandomSource random = level.getRandom();
        for (Capsule capsule : drawn()) {
            double t = capsule.seconds(level, 0);
            Vec3 pad = capsule.launch;
            if (!capsule.launched) {
                capsule.launched = true;
                level.playLocalSound(pad.x, pad.y, pad.z, SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 2.5F, 1.6F, false);
                level.playLocalSound(pad.x, pad.y, pad.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 2.5F, 0.7F, false);
                burst(level, random, ParticleTypes.ELECTRIC_SPARK, pad.x, pad.y + 0.2, pad.z, Math.round(28 * detail), 0.35);
                burst(level, random, ParticleTypes.CLOUD, pad.x, pad.y + 0.1, pad.z, Math.round(10 * detail), 0.12);
            }
            if (t < CapsuleMotion.LAUNCH_SECONDS && detail > 0) {
                double foot = capsule.y(t);
                int count = detail >= 1 ? 2 : random.nextFloat() < detail ? 1 : 0;
                burst(level, random, ParticleTypes.FLAME, pad.x, foot - 0.1, pad.z, count, 0.04);
            }
            if (!capsule.flashed && t >= CapsuleMotion.RISE_SECONDS) {
                capsule.flashed = true;
                burst(level, random, ParticleTypes.FIREWORK, pad.x, capsule.summitY + HEIGHT + FLASH_ABOVE, pad.z, Math.round(40 * detail), 0.45);
                burst(level, random, ParticleTypes.END_ROD, pad.x, capsule.summitY + HEIGHT + FLASH_ABOVE, pad.z, Math.round(16 * detail), 0.2);
            }
        }
    }

    /** 1, 0.4 or 0: how much of the optional sparks the vanilla particle setting allows. */
    private static float detail(Minecraft mc) {
        ParticleStatus status = mc.options.particles().get();
        return status == ParticleStatus.ALL ? 1 : status == ParticleStatus.DECREASED ? 0.4F : 0;
    }

    /** Far from the player like the summit, so past the 32-block particle range: counts already follow the setting. */
    private static void burst(ClientLevel level, RandomSource random, ParticleOptions type, double x, double y, double z, int count, double speed) {
        for (int i = 0; i < count; i++) {
            double vx = (random.nextDouble() - 0.5) * 2 * speed;
            double vy = random.nextDouble() * speed;
            double vz = (random.nextDouble() - 0.5) * 2 * speed;
            level.addAlwaysVisibleParticle(type, true, x, y, z, vx, vy, vz);
        }
    }

    // ---- every frame: hull, glow, trail, flash, label ----------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || FLYING.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level != flyingIn) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f matrix = pose.last().pose();
        List<Capsule> drawn = drawn();
        VertexConsumer hull = buffers.getBuffer(CapsuleRenderTypes.HULL);
        for (Capsule capsule : drawn) {
            double t = capsule.seconds(level, partial);
            if (t <= CapsuleMotion.RISE_SECONDS + 0.25) {
                float x = (float) (capsule.launch.x - cam.x);
                float y = (float) (capsule.y(t) - cam.y);
                float z = (float) (capsule.launch.z - cam.z);
                float fade = (float) CapsuleMotion.distanceFade(Math.sqrt(x * x + z * z));
                hull(hull, matrix, x, y, z, (float) (t * 0.8), fade);
            }
        }
        buffers.endBatch(CapsuleRenderTypes.HULL);
        BeamBrush brush = new BeamBrush(buffers.getBuffer(AcceleratorRenderTypes.GLOW), matrix, 0, 0, 0);
        for (Capsule capsule : drawn) {
            glow(brush, capsule, capsule.seconds(level, partial), cam);
        }
        buffers.endBatch(AcceleratorRenderTypes.GLOW);
        for (Capsule capsule : drawn) {
            label(mc.font, pose, buffers, camera, capsule, capsule.seconds(level, partial));
        }
        buffers.endBatch();
    }

    private static void hull(VertexConsumer out, Matrix4f matrix, float x, float y, float z, float spin, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        for (int band = 0; band < BANDS.length; band++) {
            float h0 = PROFILE[band][0];
            float r0 = PROFILE[band][1];
            float h1 = PROFILE[band + 1][0];
            float r1 = PROFILE[band + 1][1];
            boolean glowing = band == WINDOW_BAND;
            float[] colour = rgb(BANDS[band]);
            float slope = (r0 - r1) / Math.max(0.01F, h1 - h0);
            for (int side = 0; side < SIDES; side++) {
                double a0 = spin + Math.PI * 2 * side / SIDES;
                double a1 = spin + Math.PI * 2 * (side + 1) / SIDES;
                double mid = (a0 + a1) / 2;
                float shade = glowing ? 1 : shade((float) Math.cos(mid), slope, (float) Math.sin(mid));
                float cr = colour[0] * shade;
                float cg = colour[1] * shade;
                float cb = colour[2] * shade;
                float c0 = (float) Math.cos(a0);
                float s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1);
                float s1 = (float) Math.sin(a1);
                out.addVertex(matrix, x + c0 * r0, y + h0, z + s0 * r0).setColor(cr, cg, cb, alpha);
                out.addVertex(matrix, x + c1 * r0, y + h0, z + s1 * r0).setColor(cr, cg, cb, alpha);
                out.addVertex(matrix, x + c1 * r1, y + h1, z + s1 * r1).setColor(cr, cg, cb, alpha);
                out.addVertex(matrix, x + c0 * r1, y + h1, z + s0 * r1).setColor(cr, cg, cb, alpha);
            }
        }
    }

    /** Lambert light from the upper south-east over a dark ambient, so the round hull reads as round. */
    private static float shade(float nx, float ny, float nz) {
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        float lambert = (nx * 0.42F + ny * 0.78F + nz * 0.46F) / length;
        return 0.5F + 0.6F * Math.max(0, lambert);
    }

    private static void glow(BeamBrush brush, Capsule capsule, double t, Vec3 cam) {
        float x = (float) (capsule.launch.x - cam.x);
        float z = (float) (capsule.launch.z - cam.z);
        float pad = (float) (capsule.launch.y - cam.y);
        float fade = (float) CapsuleMotion.distanceFade(Math.sqrt(x * x + z * z));
        if (t < 1.5) {
            float p = (float) (t / 1.5);
            brush.dot(x, pad + 0.2F, z, 2.2F + 3F * p, capsule.trail[0], capsule.trail[1], capsule.trail[2], 0.8F * (1 - p) * fade);
        }
        if (t <= CapsuleMotion.RISE_SECONDS) {
            float foot = (float) (capsule.y(t) - cam.y);
            float centre = foot + HEIGHT * 0.6F;
            float distance = brush.distance(x, centre, z);
            float halo = 1.6F + distance * 0.018F;
            brush.dot(x, centre, z, halo, TEAL[0], TEAL[1], TEAL[2], 0.85F * fade);
            brush.dot(x, centre, z, 0.7F + distance * 0.006F, WHITE[0], WHITE[1], WHITE[2], 0.6F * fade);
            double climb = capsule.summitY - capsule.launch.y;
            float length = (float) Math.min(capsule.y(t) - capsule.launch.y, 0.2 + CapsuleMotion.speed(t) * climb * 0.8);
            if (length > 0.05F) {
                float width = 0.5F + distance * 0.006F;
                float[] c = capsule.trail;
                brush.ribbon(x, foot, z, x, foot - length, z, width, width * 0.2F, c[0], c[1], c[2], 0.95F * fade, 0);
                brush.ribbon(x, foot, z, x, foot - length * 0.45F, z, width * 0.35F, width * 0.1F, WHITE[0], WHITE[1], WHITE[2], 0.7F * fade, 0);
            }
        }
        double flash = CapsuleMotion.flash(t);
        if (flash >= 0) {
            float top = (float) (capsule.summitY + HEIGHT + FLASH_ABOVE - cam.y);
            float p = (float) flash;
            float strength = (1 - p) * (1 - p) * fade;
            float[] c = capsule.trail;
            brush.dot(x, top, z, 4F + 18F * p, c[0], c[1], c[2], strength);
            brush.dot(x, top, z, 2F + 6F * p, WHITE[0], WHITE[1], WHITE[2], strength);
        }
    }

    /**
     * Drawn through blocks, since the tether's own base would cut it, with a shadow and no plate: a see-through plate
     * is drawn after the glyphs and would cover them.
     */
    private static void label(Font font, PoseStack pose, MultiBufferSource buffers, Camera camera, Capsule capsule, double t) {
        float alpha = (float) CapsuleMotion.labelAlpha(t);
        if (alpha < 0.05F) {
            return;
        }
        Vec3 cam = camera.getPosition();
        Vec3 at = capsule.launch.add(0, 4.5, 0);
        double distance = at.distanceTo(cam);
        float scale = (float) Math.max(0.03, Math.min(0.3, distance * 0.0032)) * (float) CapsuleMotion.distanceFade(distance);
        if (scale <= 0.001F) {
            return;
        }
        pose.pushPose();
        pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        pose.mulPose(camera.rotation());
        pose.scale(scale, -scale, scale);
        float width = font.getSplitter().stringWidth(capsule.label);
        int alphaBits = Math.round(alpha * 255) << 24;
        font.drawInBatch(capsule.label, -width / 2, 0, alphaBits | 0xFFFFFF, true, pose.last().pose(), buffers,
                Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static float[] rgb(int argb) {
        return new float[]{(argb >> 16 & 0xFF) / 255F, (argb >> 8 & 0xFF) / 255F, (argb & 0xFF) / 255F};
    }
}
