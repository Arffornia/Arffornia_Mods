package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.sound.FadingSound;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** The sounds of a flight, each played by the client when its own clock passes the moment. */
final class RocketSounds {
    /** A bigger step is a jump in time, not a frame: its sounds are over. */
    private static final double LONGEST_STEP = 1;
    private static final int FADE_IN_TICKS = 4;
    /** A loop the game would not play, as with the volume at zero, is asked for again this much later. */
    private static final int RETRY_TICKS = 20;
    private static final double PAD_HEIGHT = RocketMotion.PAD / 16, BOOSTER_X = RocketMotion.BX / 16;

    private static final Map<Playing, LoopSound> loops = new HashMap<>();

    private record Playing(RocketView site, RocketCues.Loop loop) {
    }

    private RocketSounds() {
    }

    static void play(RocketView site, double before) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (RocketCues.Loop loop : RocketCues.LOOPS) {
            if (loop.volume().at(site, distance(site, loop.from())) > 0) {
                keepPlaying(new Playing(site, loop), level.getGameTime());
            }
        }
        double now = site.seconds;
        if (now <= before || now - before > LONGEST_STEP || now < 0) {
            return;
        }
        if (before < 0.05 && now >= 0.05) {
            Vec3 lever = site.toWorld(0, 3, 9.5);
            level.playLocalSound(lever.x, lever.y, lever.z, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, 0.6F, false);
        }
        for (RocketCues.Cue cue : site.cues()) {
            if (before < cue.at() && now >= cue.at()) {
                Vec3 from = position(site, cue.from());
                level.playLocalSound(from.x, from.y, from.z, ModSounds.get(cue.sound()), SoundSource.BLOCKS, cue.volume(), cue.pitch(), false);
            }
        }
    }

    private static void keepPlaying(Playing playing, long tick) {
        SoundManager sounds = Minecraft.getInstance().getSoundManager();
        LoopSound sound = loops.get(playing);
        if (sound != null && (tick - sound.askedAt < RETRY_TICKS && !sound.isStopped() || sounds.isActive(sound))) {
            return;
        }
        loops.values().removeIf(old -> !sounds.isActive(old));
        sound = new LoopSound(playing, tick);
        loops.put(playing, sound);
        sounds.play(sound);
    }

    static Vec3 position(RocketView site, RocketCues.From from) {
        return switch (from) {
            case PAD -> site.toWorld(0, PAD_HEIGHT, 0);
            case TOWER -> site.toWorld(0, PAD_HEIGHT + 15, -9);
            case SHIP -> bone(site, RocketBone.SHIP, 0);
            case BOOSTERS -> bone(site, RocketBone.BOOSTER_R, BOOSTER_X);
        };
    }

    /** The foot of a stage, where its engines are. */
    private static Vec3 bone(RocketView site, RocketBone bone, double restX) {
        RocketPose pose = site.pose;
        return site.toWorld(restX + pose.get(bone, RocketPose.X) / 16, PAD_HEIGHT + pose.get(bone, RocketPose.Y) / 16, pose.get(bone, RocketPose.Z) / 16);
    }

    private static double distance(RocketView site, RocketCues.From from) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(position(site, from));
    }

    private static final class LoopSound extends FadingSound {
        private final Playing playing;
        private final long askedAt;

        LoopSound(Playing playing, long tick) {
            super(ModSounds.get(playing.loop().sound()), true, FADE_IN_TICKS);
            this.playing = playing;
            askedAt = tick;
            pitch = wantedPitch();
            moveTo(position());
        }

        @Override
        protected float wantedVolume() {
            RocketView site = playing.site();
            return RocketClient.sites().contains(site) ? playing.loop().volume().at(site, distance(site, playing.loop().from())) : 0;
        }

        @Override
        protected float wantedPitch() {
            return playing.loop().pitch().at(playing.site(), 0);
        }

        @Override
        protected Vec3 position() {
            return RocketSounds.position(playing.site(), playing.loop().from());
        }
    }
}
