package fr.thegostsniperfr.arffornia.client.station;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.accelerator.AcceleratorRenderTypes;
import fr.thegostsniperfr.arffornia.client.accelerator.BeamBrush;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.network.ClientboundCapsuleLaunchPacket;
import fr.thegostsniperfr.arffornia.zone.ZoneManifest.Tether.Section;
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
 * then everything (climb, light wave, sparks, sounds, summit burst, label) comes from {@link CapsuleMotion} and the client
 * clock. At most {@link #DRAWN} capsules are drawn at once, the newest.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class TetherCapsules {
    static final int DRAWN = 3;
    private static final int REMEMBERED = 8;
    static final float HEIGHT = 4F;
    /** Rings of the hull from its foot to its nose, as fractions of {@link #HEIGHT}: height and radius. */
    private static final float[][] PROFILE = {
            {0.00F, 0.08F}, {0.09F, 0.23F}, {0.24F, 0.31F}, {0.41F, 0.32F}, {0.56F, 0.32F},
            {0.72F, 0.29F}, {0.87F, 0.19F}, {1.00F, 0.03F}};
    /** One colour per band between two rings. */
    private static final int[] BANDS = {
            ArfTokens.PLUM_850, ArfTokens.PLUM_700, ArfTokens.PLUM_700, ArfTokens.BRAND_ORANGE,
            ArfTokens.BRAND_TEAL, ArfTokens.PLUM_700, ArfTokens.BRAND_ORANGE};
    /** The window band glows: drawn unshaded. */
    private static final int WINDOW_BAND = 4;
    private static final int SIDES = 12;
    /** How far out from its track the capsule rides, so the tether's own trims never cut it. */
    private static final double OUTWARD = 1.5;
    /** The light wave sits this far off the tether's faces. */
    private static final float WAVE_OUTSET = 0.06F;
    private static final double WAVE_STEP = 1.5;
    /** The summit ring opens this high above the tether's top, over the crown's spires. */
    private static final float BURST_ABOVE = 16F;
    private static final float BURST_RADIUS = 20F;
    private static final float BEAM_HEIGHT = 60F;
    private static final float[] TEAL = rgb(ArfTokens.BRAND_TEAL);
    private static final float[] WHITE = {1, 1, 1};

    private static final class Capsule {
        final double axisX;
        final double axisZ;
        final List<Section> sections;
        final Vec3 launch;
        final double bodyX;
        final double bodyZ;
        final double summitY;
        final float[] trail;
        final Component label;
        final long startTick;
        boolean launched;
        boolean flashed;

        Capsule(ClientboundCapsuleLaunchPacket packet, long startTick) {
            this.axisX = packet.axisX();
            this.axisZ = packet.axisZ();
            this.sections = packet.sections();
            this.launch = new Vec3(packet.x(), packet.y(), packet.z());
            double dx = packet.x() - packet.axisX();
            double dz = packet.z() - packet.axisZ();
            double length = Math.sqrt(dx * dx + dz * dz);
            this.bodyX = packet.x() + (length > 1.0E-3 ? dx / length * OUTWARD : 0);
            this.bodyZ = packet.z() + (length > 1.0E-3 ? dz / length * OUTWARD : 0);
            this.summitY = packet.summitY();
            this.trail = rgb(trailColour(packet.stage()));
            this.label = packet.label();
            this.startTick = startTick;
        }

        double seconds(ClientLevel level, float partialTick) {
            return (level.getGameTime() - startTick + partialTick) / 20.0;
        }

        double y(double seconds) {
            return launch.y + CapsuleMotion.fraction(seconds) * climb();
        }

        double climb() {
            return summitY - launch.y;
        }

        double top() {
            return summitY + HEIGHT;
        }

        int radiusAt(double y) {
            int radius = sections.isEmpty() ? 1 : sections.getFirst().radius();
            for (Section section : sections) {
                if (section.fromY() <= y) {
                    radius = section.radius();
                }
            }
            return radius;
        }

        double nextSectionAbove(double y) {
            for (Section section : sections) {
                if (section.fromY() > y + 1.0E-6) {
                    return section.fromY();
                }
            }
            return Double.MAX_VALUE;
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
                int count = detail >= 1 ? 3 : random.nextFloat() < detail ? 1 : 0;
                burst(level, random, ParticleTypes.FLAME, capsule.bodyX, foot - 0.1, capsule.bodyZ, count, 0.06);
            }
            if (!capsule.flashed && t >= CapsuleMotion.RISE_SECONDS) {
                capsule.flashed = true;
                double crown = capsule.top() + BURST_ABOVE;
                burst(level, random, ParticleTypes.FIREWORK, capsule.axisX, crown, capsule.axisZ, Math.round(48 * detail), 0.6);
                burst(level, random, ParticleTypes.END_ROD, capsule.axisX, crown, capsule.axisZ, Math.round(20 * detail), 0.3);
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

    // ---- every frame: hull, wave, glow, summit burst, label -----------------------------------------------------------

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
                float x = (float) (capsule.bodyX - cam.x);
                float y = (float) (capsule.y(t) - cam.y);
                float z = (float) (capsule.bodyZ - cam.z);
                hull(hull, matrix, x, y, z, (float) (t * 0.8), fade(capsule, cam));
            }
        }
        buffers.endBatch(CapsuleRenderTypes.HULL);
        // Terrain fog is a cylinder that also counts height: it would swallow the summit burst seen from the spawn 240
        // blocks below, so the light layers go without it.
        float fogStart = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        VertexConsumer glowOut = buffers.getBuffer(AcceleratorRenderTypes.GLOW);
        BeamBrush glow = new BeamBrush(glowOut, matrix, 0, 0, 0);
        for (Capsule capsule : drawn) {
            double t = capsule.seconds(level, partial);
            wave(glowOut, matrix, capsule, t, cam);
            glow(glow, capsule, t, cam);
            summitBurst(glowOut, matrix, glow, capsule, t, cam);
        }
        buffers.endBatch(AcceleratorRenderTypes.GLOW);
        BeamBrush bloom = new BeamBrush(buffers.getBuffer(CapsuleRenderTypes.BLOOM), matrix, 0, 0, 0);
        for (Capsule capsule : drawn) {
            bloom(bloom, capsule, capsule.seconds(level, partial), cam);
        }
        buffers.endBatch(CapsuleRenderTypes.BLOOM);
        RenderSystem.setShaderFogStart(fogStart);
        for (Capsule capsule : drawn) {
            label(mc.font, pose, buffers, camera, capsule, capsule.seconds(level, partial));
        }
        buffers.endBatch();
    }

    /** Faded by the horizontal distance to the tether: a player at its foot looking up at the summit still sees it all. */
    private static float fade(Capsule capsule, Vec3 cam) {
        return (float) CapsuleMotion.distanceFade(horizontal(capsule, cam));
    }

    private static double horizontal(Capsule capsule, Vec3 cam) {
        double dx = capsule.axisX - cam.x;
        double dz = capsule.axisZ - cam.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void hull(VertexConsumer out, Matrix4f matrix, float x, float y, float z, float spin, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        for (int band = 0; band < BANDS.length; band++) {
            float h0 = PROFILE[band][0] * HEIGHT;
            float r0 = PROFILE[band][1] * HEIGHT;
            float h1 = PROFILE[band + 1][0] * HEIGHT;
            float r1 = PROFILE[band + 1][1] * HEIGHT;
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

    /**
     * The light wave on the tether's faces, all the way round so no deck or collar hides all of it: from where the
     * {@link CapsuleMotion#TRAIL_SECONDS} trail starts to just above the band, cut at each change of section.
     */
    private static void wave(VertexConsumer out, Matrix4f matrix, Capsule capsule, double t, Vec3 cam) {
        float fade = fade(capsule, cam);
        if (fade <= 0.01F || t >= CapsuleMotion.LIFE_SECONDS) {
            return;
        }
        double start = capsule.launch.y + HEIGHT / 2;
        double climb = capsule.climb();
        double head = start + CapsuleMotion.fraction(t) * climb;
        double lo = Math.max(capsule.launch.y, start + CapsuleMotion.fraction(t - CapsuleMotion.TRAIL_SECONDS) * climb);
        double hi = Math.min(capsule.top(), head + CapsuleMotion.WAVE_HALF);
        float[] c = capsule.trail;
        double y0 = lo;
        while (y0 < hi - 1.0E-3) {
            double y1 = Math.min(Math.min(y0 + WAVE_STEP, hi), capsule.nextSectionAbove(y0));
            float a0 = (float) CapsuleMotion.wave(y0 - start, climb, t) * fade;
            float a1 = (float) CapsuleMotion.wave(y1 - start, climb, t) * fade;
            if (a0 > 0.003F || a1 > 0.003F) {
                int radius = capsule.radiusAt(y0);
                float half = radius + 0.5F + WAVE_OUTSET;
                float chamfer = radius >= 2 ? 1 : 0;
                float bottom = (float) (y0 - cam.y);
                float top = (float) (y1 - cam.y);
                float x = (float) (capsule.axisX - cam.x);
                float z = (float) (capsule.axisZ - cam.z);
                ring(out, matrix, x, z, half, chamfer, bottom, top, c[0], c[1], c[2], a0, a1);
                ring(out, matrix, x, z, half, chamfer, bottom, top, 1, 1, 1, a0 * a0 * 0.55F, a1 * a1 * 0.55F);
            }
            y0 = y1;
        }
    }

    /** One storey of the tether's outline, a square with its corners cut when it has any. */
    private static void ring(VertexConsumer out, Matrix4f matrix, float x, float z, float half, float chamfer, float bottom, float top,
                             float r, float g, float b, float alphaBottom, float alphaTop) {
        float in = half - chamfer;
        float[] px = chamfer > 0 ? new float[]{half, in, -in, -half, -half, -in, in, half} : new float[]{half, -half, -half, half};
        float[] pz = chamfer > 0 ? new float[]{in, half, half, in, -in, -half, -half, -in} : new float[]{half, half, -half, -half};
        for (int i = 0; i < px.length; i++) {
            int j = (i + 1) % px.length;
            out.addVertex(matrix, x + px[i], bottom, z + pz[i]).setColor(r, g, b, alphaBottom);
            out.addVertex(matrix, x + px[j], bottom, z + pz[j]).setColor(r, g, b, alphaBottom);
            out.addVertex(matrix, x + px[j], top, z + pz[j]).setColor(r, g, b, alphaTop);
            out.addVertex(matrix, x + px[i], top, z + pz[i]).setColor(r, g, b, alphaTop);
        }
    }

    /** Halo radius growing with distance, so it stays a dozen pixels tall on a 1080p screen 200 blocks away. */
    private static float halo(float distance) {
        return Math.max(2.8F, distance * 0.026F);
    }

    private static void glow(BeamBrush brush, Capsule capsule, double t, Vec3 cam) {
        float fade = fade(capsule, cam);
        float px = (float) (capsule.launch.x - cam.x);
        float pz = (float) (capsule.launch.z - cam.z);
        float pad = (float) (capsule.launch.y - cam.y);
        if (t < 1.5) {
            float p = (float) (t / 1.5);
            brush.dot(px, pad + 0.2F, pz, 3F + 5F * p, capsule.trail[0], capsule.trail[1], capsule.trail[2], 0.9F * (1 - p) * fade);
        }
        if (t > CapsuleMotion.RISE_SECONDS) {
            return;
        }
        float x = (float) (capsule.bodyX - cam.x);
        float z = (float) (capsule.bodyZ - cam.z);
        float foot = (float) (capsule.y(t) - cam.y);
        float centre = foot + HEIGHT * 0.55F;
        float distance = brush.distance(x, centre, z);
        brush.dot(x, centre, z, halo(distance), TEAL[0], TEAL[1], TEAL[2], 0.85F * fade);
        brush.dot(x, centre, z, halo(distance) * 0.4F, WHITE[0], WHITE[1], WHITE[2], 0.7F * fade);
        float length = (float) Math.min(capsule.y(t) - capsule.launch.y, 0.5 + CapsuleMotion.speed(t) * capsule.climb() * 0.9);
        if (length > 0.05F) {
            float width = 1.1F + distance * 0.008F;
            float[] c = capsule.trail;
            brush.ribbon(x, foot, z, x, foot - length, z, width, width * 0.2F, c[0], c[1], c[2], 0.95F * fade, 0);
            brush.ribbon(x, foot, z, x, foot - length * 0.45F, z, width * 0.35F, width * 0.1F, WHITE[0], WHITE[1], WHITE[2], 0.7F * fade, 0);
        }
    }

    /**
     * At the summit: a ring of light opening flat over the crown to {@link #BURST_RADIUS} blocks, which a player below
     * sees around the cap, a white flash and a short beam pulse straight up.
     */
    private static void summitBurst(VertexConsumer out, Matrix4f matrix, BeamBrush brush, Capsule capsule, double t, Vec3 cam) {
        double flash = CapsuleMotion.flash(t);
        if (flash < 0) {
            return;
        }
        float fade = fade(capsule, cam);
        float p = (float) flash;
        float strength = (float) Math.pow(1 - p, 1.5) * fade;
        float x = (float) (capsule.axisX - cam.x);
        float z = (float) (capsule.axisZ - cam.z);
        float y = (float) (capsule.top() + BURST_ABOVE - cam.y);
        float radius = BURST_RADIUS * (1 - (1 - p) * (1 - p));
        float width = 1.5F + 3F * p;
        float[] c = capsule.trail;
        flatRing(out, matrix, x, y, z, radius, width, c[0], c[1], c[2], strength);
        flatRing(out, matrix, x, y, z, radius, width * 0.35F, 1, 1, 1, strength * 0.8F);
        float distance = brush.distance(x, y, z);
        brush.dot(x, y, z, 5F + distance * 0.02F + 8F * p, 1, 1, 1, strength);
        float pulse = (float) Math.sin(Math.PI * Math.min(1, p * 1.6)) * fade;
        float beam = 1.2F + distance * 0.006F;
        float base = (float) (capsule.top() + 2 - cam.y);
        brush.ribbon(x, base, z, x, base + BEAM_HEIGHT, z, beam, beam * 0.3F, c[0], c[1], c[2], pulse, 0);
        brush.ribbon(x, base, z, x, base + BEAM_HEIGHT * 0.6F, z, beam * 0.4F, beam * 0.1F, 1, 1, 1, pulse * 0.8F, 0);
    }

    private static void flatRing(VertexConsumer out, Matrix4f matrix, float x, float y, float z, float radius, float width,
                                 float r, float g, float b, float alpha) {
        if (alpha <= 0.003F || radius <= 0.05F) {
            return;
        }
        int sides = 48;
        float inner = Math.max(0, radius - width);
        float outer = radius + width * 0.5F;
        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2 * i / sides;
            double a1 = Math.PI * 2 * (i + 1) / sides;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            out.addVertex(matrix, x + c0 * inner, y, z + s0 * inner).setColor(r, g, b, 0);
            out.addVertex(matrix, x + c1 * inner, y, z + s1 * inner).setColor(r, g, b, 0);
            out.addVertex(matrix, x + c1 * radius, y, z + s1 * radius).setColor(r, g, b, alpha);
            out.addVertex(matrix, x + c0 * radius, y, z + s0 * radius).setColor(r, g, b, alpha);
            out.addVertex(matrix, x + c0 * radius, y, z + s0 * radius).setColor(r, g, b, alpha);
            out.addVertex(matrix, x + c1 * radius, y, z + s1 * radius).setColor(r, g, b, alpha);
            out.addVertex(matrix, x + c1 * outer, y, z + s1 * outer).setColor(r, g, b, 0);
            out.addVertex(matrix, x + c0 * outer, y, z + s0 * outer).setColor(r, g, b, 0);
        }
    }

    /**
     * Soft light around the capsule and the wave's head drawn over blocks, like a camera's bloom: what reads from the
     * spawn when the halfway deck stands in front. None close to the tether, where it would shine through walls.
     */
    private static void bloom(BeamBrush brush, Capsule capsule, double t, Vec3 cam) {
        float near = (float) Math.max(0, Math.min(1, (horizontal(capsule, cam) - 12) / 20));
        float strength = near * fade(capsule, cam);
        if (strength <= 0.01F || t > CapsuleMotion.RISE_SECONDS) {
            return;
        }
        float x = (float) (capsule.bodyX - cam.x);
        float z = (float) (capsule.bodyZ - cam.z);
        float centre = (float) (capsule.y(t) + HEIGHT * 0.55 - cam.y);
        float distance = brush.distance(x, centre, z);
        float[] c = capsule.trail;
        brush.dot(x, centre, z, halo(distance) * 1.3F, c[0], c[1], c[2], 0.45F * strength);
        brush.dot(x, centre, z, halo(distance) * 0.5F, 1, 1, 1, 0.35F * strength);
        float ax = (float) (capsule.axisX - cam.x);
        float az = (float) (capsule.axisZ - cam.z);
        float width = capsule.radiusAt(capsule.y(t)) + 2.5F + distance * 0.01F;
        float h = (float) CapsuleMotion.WAVE_HALF;
        brush.ribbon(ax, centre - h, az, ax, centre, az, width * 0.6F, width, c[0], c[1], c[2], 0, 0.3F * strength);
        brush.ribbon(ax, centre, az, ax, centre + h, az, width, width * 0.6F, c[0], c[1], c[2], 0.3F * strength, 0);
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
        Vec3 at = capsule.launch.add(0, HEIGHT + 2.5, 0);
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
