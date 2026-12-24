package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundCargoShotPacket;
import fr.thegostsniperfr.arffornia.rocket.CargoShot;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/** The fire, the smoke and the sounds of a {@link CargoShot}; {@link RocketView} moves the pallets. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
final class CargoShots {
    private static final int SIDES = 8;
    /** Puffs a second behind each pallet, and how fast the smoke under it is pushed aside on the ground. */
    private static final double PUFFS = 22, BLOWN = 0.22;
    private static final double GROUND_SMOKE_BELOW = 5;

    private CargoShots() {
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        private Setup() {
        }

        @SubscribeEvent
        static void onSetup(FMLClientSetupEvent event) {
            ClientboundCargoShotPacket.showWith(CargoShots::launch);
        }
    }

    private static void launch(ClientboundCargoShotPacket packet) {
        RocketClient.sites().stream().filter(site -> site.post.equals(packet.post())).forEach(site -> {
            site.shoot(packet.goods());
            site.playedCargo = 0;
        });
    }

    private static Vec3 foot(RocketView site, int stand, double since) {
        RocketSite.Stand at = RocketSite.STANDS.get(stand);
        return site.toWorld(at.x() / 16, CargoShot.height(since), at.z() / 16 + CargoShot.drift(since));
    }

    @SubscribeEvent
    static void onFrame(RenderFrameEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (RocketView site : RocketClient.sites()) {
            if (site.isShooting()) {
                List<Integer> stands = site.level().stands();
                for (int place = 0; place < stands.size(); place++) {
                    trail(level, site, stands.get(place), CargoShot.since(site.playedCargo, place), CargoShot.since(site.sinceCargo, place));
                }
                site.playedCargo = site.sinceCargo;
            }
        }
    }

    private static void trail(ClientLevel level, RocketView site, int stand, double before, double now) {
        play(level, site, stand, before, now, 0.05, ArfSound.VENT, 0.7F, 1.2F);
        play(level, site, stand, before, now, CargoShot.WARM - 0.3, ArfSound.IGNITION, 0.8F, 1.3F);
        RandomSource random = level.random;
        for (int puff = (int) Math.ceil(before * PUFFS); puff < now * PUFFS; puff++) {
            double at = puff / PUFFS;
            if (CargoShot.flame(at) <= 0) {
                continue;
            }
            Vec3 foot = foot(site, stand, at);
            level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, foot.x + random.triangle(0, 0.35), foot.y - 0.3, foot.z + random.triangle(0, 0.35), 0, -0.01, 0);
            if (CargoShot.height(at) < GROUND_SMOKE_BELOW) {
                for (int i = 0; i < 3; i++) {
                    double angle = random.nextDouble() * Math.PI * 2, speed = BLOWN * CargoShot.flame(at) * (0.6 + random.nextDouble());
                    level.addParticle(ParticleTypes.CLOUD, true, foot.x + Math.cos(angle) * 0.8, site.centre.y + 0.2, foot.z + Math.sin(angle) * 0.8,
                            Math.cos(angle) * speed, 0.02, Math.sin(angle) * speed);
                }
            }
        }
    }

    private static void play(ClientLevel level, RocketView site, int stand, double before, double now, double at, ArfSound sound, float volume, float pitch) {
        if (before < at && now >= at) {
            Vec3 from = foot(site, stand, 0);
            level.playLocalSound(from.x, from.y, from.z, ModSounds.get(sound), SoundSource.BLOCKS, volume, pitch, false);
        }
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RocketClient.sites().stream().noneMatch(RocketView::isShooting)) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer fire = buffers.getBuffer(RenderType.lightning());
        for (RocketView site : RocketClient.sites()) {
            List<Integer> stands = site.level().stands();
            for (int place = 0; site.isShooting() && place < stands.size(); place++) {
                double since = CargoShot.since(site.sinceCargo, place);
                float power = (float) CargoShot.flame(since);
                if (power > 0) {
                    Vec3 foot = foot(site, stands.get(place), since).subtract(camera);
                    PoseStack pose = new PoseStack();
                    pose.mulPose(event.getModelViewMatrix());
                    pose.translate(foot.x, foot.y, foot.z);
                    float flicker = 1 + 0.12F * (float) Math.sin(since * 61) + 0.08F * (float) Math.sin(since * 97);
                    float length = Math.min(3.6F * power * flicker, (float) CargoShot.height(since) + 0.25F);
                    jet(fire, pose.last().pose(), 0.55F * power, length, 1, 0.45F, 0.08F, 0.75F);
                    jet(fire, pose.last().pose(), 0.3F * power, length * 0.6F, 1, 0.92F, 0.7F, 0.95F);
                }
            }
        }
        buffers.endBatch(RenderType.lightning());
    }

    /** A cone of fire hanging from the pallet, bright where it starts and gone at its tip. */
    private static void jet(VertexConsumer fire, Matrix4f at, float radius, float length, float red, float green, float blue, float alpha) {
        for (int side = 0; side < SIDES; side++) {
            double from = Math.PI * 2 * side / SIDES, to = Math.PI * 2 * (side + 1) / SIDES;
            float x1 = (float) Math.cos(from) * radius, z1 = (float) Math.sin(from) * radius, x2 = (float) Math.cos(to) * radius, z2 = (float) Math.sin(to) * radius;
            for (boolean isFront : new boolean[] {true, false}) {
                float ax = isFront ? x1 : x2, az = isFront ? z1 : z2, bx = isFront ? x2 : x1, bz = isFront ? z2 : z1;
                fire.addVertex(at, ax, 0, az).setColor(red, green, blue, alpha);
                fire.addVertex(at, bx, 0, bz).setColor(red, green, blue, alpha);
                fire.addVertex(at, bx * 0.25F, -length, bz * 0.25F).setColor(red, green * 0.6F, blue, 0);
                fire.addVertex(at, ax * 0.25F, -length, az * 0.25F).setColor(red, green * 0.6F, blue, 0);
            }
        }
    }
}
