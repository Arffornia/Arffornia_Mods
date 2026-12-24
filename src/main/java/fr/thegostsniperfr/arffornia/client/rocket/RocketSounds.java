package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** The few sounds of a flight, each played by the client when its own clock passes the moment. */
final class RocketSounds {
    /** A bigger step is a jump in time, not a frame: its sounds are over. */
    private static final double LONGEST_STEP = 1;
    private static final double ROAR_EVERY = 0.7, ROAR_LASTS = 9;

    private RocketSounds() {
    }

    static void play(RocketView site, double before) {
        double now = site.seconds;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || now <= before || now - before > LONGEST_STEP || now < 0) {
            return;
        }
        RocketMotion.Timing g = site.timing;
        float size = 0.7F + 0.3F * g.grade.ordinal();
        cue(level, site, before, 0.05, SoundEvents.LEVER_CLICK, 1, 0.6F, 3, 9.5);
        cue(level, site, before, g.ignition, SoundEvents.FIREWORK_ROCKET_LAUNCH, 7 * size, 0.5F, 20, 0);
        cue(level, site, before, g.liftoff, SoundEvents.GENERIC_EXPLODE.value(), 8 * size, 0.5F, 20, 0);
        for (double at = g.ignition; at < g.liftoff + ROAR_LASTS; at += ROAR_EVERY) {
            cue(level, site, before, at, SoundEvents.BLAZE_SHOOT, (float) (7 * size * (1 - Math.max(0, at - g.liftoff) / (ROAR_LASTS + 1))), 0.5F, 24, 0);
        }
        if (g.boosters) {
            cue(level, site, before, g.separation, SoundEvents.FIREWORK_ROCKET_BLAST_FAR, 9, 0.6F, 60, 0);
            cue(level, site, before, g.boostersCaught - RocketMotion.WARM + 6, SoundEvents.FIREWORK_ROCKET_LAUNCH, 7, 0.5F, 45, 0);
            cue(level, site, before, g.boostersCaught, SoundEvents.ANVIL_LAND, 5, 0.5F, 45, 0);
        }
        cue(level, site, before, g.shipCaught - RocketMotion.SHIP_WARM + 5, SoundEvents.FIREWORK_ROCKET_LAUNCH, 7, 0.5F, 60, 0);
        cue(level, site, before, g.shipCaught, SoundEvents.ANVIL_LAND, 5, 0.5F, 60, 0);
        cue(level, site, before, g.seated(), SoundEvents.PISTON_EXTEND, 3, 0.5F, 21, 0);
        cue(level, site, before, g.refuel(), SoundEvents.BREWING_STAND_BREW, 4, 0.6F, 21, 0);
    }

    private static void cue(ClientLevel level, RocketView site, double before, double at, SoundEvent sound, float volume, float pitch, double height, double front) {
        if (before < at && site.seconds >= at) {
            Vec3 from = site.toWorld(0, height, front);
            level.playLocalSound(from.x, from.y, from.z, sound, SoundSource.BLOCKS, volume, pitch, false);
        }
    }
}
