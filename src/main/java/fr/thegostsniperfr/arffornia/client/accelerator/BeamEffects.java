package fr.thegostsniperfr.arffornia.client.accelerator;

import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.BeamView;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.GuideView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * One Injector's client-side FX memory: its ring geometry (rebuilt only when a sync changes the guides), which
 * detectors collide, and the moments already given their sparks and sounds, so each collision, lap or loss emits
 * them once. Particles go through {@code Level.addParticle}, so the vanilla particle setting and its 32-block range
 * apply; on top of that every Injector shares {@link #PARTICLES_PER_TICK}.
 */
final class BeamEffects {
    /** All rings together: what a dozen detectors colliding in the same tick may spawn. */
    static final int PARTICLES_PER_TICK = 160;
    private static final int SPARKS_PER_COLLISION = 18;
    private static long budgetTick = Long.MIN_VALUE;
    private static int budget;

    private List<GuideView> ringGuides;
    private List<BlockPos> ringDetectors;
    private BeamFx.Ring ring;
    private boolean[] active = new boolean[0];
    private long activeTick = Long.MIN_VALUE;
    private long lastCycleKey = Long.MIN_VALUE;
    private int lastLap = -1;
    private long lossSeen = Long.MIN_VALUE;

    /** 1, 0.4 or 0: how much of the optional detail the vanilla particle setting allows. */
    static float detail(Minecraft mc) {
        ParticleStatus status = mc.options.particles().get();
        return status == ParticleStatus.ALL ? 1 : status == ParticleStatus.DECREASED ? 0.4F : 0;
    }

    BeamFx.Ring ring(List<GuideView> guides, BeamView view, BlockPos origin) {
        if (guides != ringGuides || !view.detectors().equals(ringDetectors)) {
            ringGuides = guides;
            ringDetectors = view.detectors();
            ring = BeamFx.ring(guides, view.detectors(), origin);
        }
        return ring;
    }

    /** The detectors that collide: loaded on this client and of the recipe's type; rechecked once per tick. */
    boolean[] activeDetectors(Level level, BeamView view) {
        if (level.getGameTime() == activeTick && active.length == view.detectors().size()) {
            return active;
        }
        activeTick = level.getGameTime();
        active = new boolean[view.detectors().size()];
        for (int d = 0; d < active.length; d++) {
            BlockPos pos = view.detectors().get(d);
            active[d] = view.detector() != null && level.isLoaded(pos)
                    && BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).equals(view.detector());
        }
        return active;
    }

    void emit(Level level, BeamFx.Ring ring, BeamView view, float now, float detail, boolean[] active) {
        BlockPos origin = ring.origin();
        switch (view.run()) {
            case SPIN_UP -> {
                int lap = (int) (BeamFx.pulseDistance(view, now, ring.length()) / Math.max(1, ring.length()));
                if (lap != lastLap) {
                    if (lastLap >= 0) {
                        float pitch = 0.6F + 1.2F * BeamFx.energy(view, now);
                        level.playLocalSound(origin, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.9F, pitch, false);
                    }
                    lastLap = lap;
                }
            }
            case COLLIDING -> {
                lastLap = -1;
                int cycle = BeamFx.cycle(view, now);
                long key = view.since() * 4096 + cycle;
                if (cycle < 0 || key == lastCycleKey) {
                    return;
                }
                lastCycleKey = key;
                for (int d = 0; d < ring.detectorCount(); d++) {
                    if (active[d]) {
                        collision(level, ring, d, detail);
                    }
                }
            }
            case BEAM_LOSS -> {
                lastLap = -1;
                if (view.since() == lossSeen || now - view.since() > 10 || view.lossFrom() == null || view.lossEnd() == null) {
                    return;
                }
                lossSeen = view.since();
                loss(level, ring, view, detail);
            }
            default -> lastLap = -1;
        }
    }

    private static void collision(Level level, BeamFx.Ring ring, int d, float detail) {
        BlockPos origin = ring.origin();
        double x = origin.getX() + ring.detectors()[d * 3];
        double y = origin.getY() + ring.detectors()[d * 3 + 1];
        double z = origin.getZ() + ring.detectors()[d * 3 + 2];
        float ax = ring.axes()[d * 3];
        float ay = ring.axes()[d * 3 + 1];
        float az = ring.axes()[d * 3 + 2];
        int sparks = Math.round(SPARKS_PER_COLLISION * detail);
        for (int i = 0; i < sparks; i++) {
            double side = i % 2 == 0 ? 2.8 : -2.8;
            double speed = 0.25 + level.random.nextDouble() * 0.35;
            spawn(level, i % 3 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.ELECTRIC_SPARK,
                    x + ax * side, y + ay * side, z + az * side,
                    ax * Math.signum(side) * speed + level.random.nextGaussian() * 0.12, level.random.nextGaussian() * 0.12 + 0.05,
                    az * Math.signum(side) * speed + level.random.nextGaussian() * 0.12);
        }
        int glints = Math.round(8 * detail);
        for (int i = 0; i < glints; i++) {
            spawn(level, ParticleTypes.END_ROD, x + level.random.nextGaussian() * 1.2, y + BeamFx.DISPLAY_HEIGHT + level.random.nextGaussian() * 1.2,
                    z + level.random.nextGaussian() * 1.2, 0, 0.01, 0);
        }
        level.playLocalSound(x, y, z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.35F, 1.7F + level.random.nextFloat() * 0.2F, false);
    }

    private static void loss(Level level, BeamFx.Ring ring, BeamView view, float detail) {
        Vec3 from = Vec3.atCenterOf(view.lossFrom());
        Vec3 end = Vec3.atCenterOf(view.lossEnd());
        int cells = (int) Math.ceil(from.distanceTo(end));
        for (int k = 0; k <= cells; k++) {
            Vec3 at = from.lerp(end, cells == 0 ? 0 : (double) k / cells);
            spawn(level, ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0, 0.03, 0);
            if (detail > 0) {
                spawn(level, ParticleTypes.FLAME, at.x, at.y, at.z, level.random.nextGaussian() * 0.03, 0.02, level.random.nextGaussian() * 0.03);
            }
        }
        if (view.lossHit()) {
            spawn(level, ParticleTypes.EXPLOSION, end.x, end.y, end.z, 0, 0, 0);
            for (int i = 0; i < Math.round(12 * detail); i++) {
                spawn(level, ParticleTypes.LAVA, end.x, end.y, end.z, 0, 0, 0);
            }
        }
        BlockPos origin = ring.origin();
        for (int n = 0; n < ring.nodeCount(); n++) {
            double x = origin.getX() + ring.nodes()[n * 3];
            double y = origin.getY() + ring.nodes()[n * 3 + 1];
            double z = origin.getZ() + ring.nodes()[n * 3 + 2];
            for (int i = 0; i < Math.round(5 * detail); i++) {
                spawn(level, ParticleTypes.ELECTRIC_SPARK, x, y, z, level.random.nextGaussian() * 0.2, level.random.nextDouble() * 0.2,
                        level.random.nextGaussian() * 0.2);
            }
        }
        level.playLocalSound(from.x, from.y, from.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.7F, 1.5F, false);
        level.playLocalSound(end.x, end.y, end.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.8F, false);
    }

    private static void spawn(Level level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
        if (level.getGameTime() != budgetTick) {
            budgetTick = level.getGameTime();
            budget = PARTICLES_PER_TICK;
        }
        if (budget <= 0) {
            return;
        }
        budget--;
        level.addParticle(type, x, y, z, vx, vy, vz);
    }
}
