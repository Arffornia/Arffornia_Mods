package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.rocket.RocketHearing.Heard;
import fr.thegostsniperfr.arffornia.client.sound.FadingSound;
import fr.thegostsniperfr.arffornia.client.sound.FarSound;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Plays what {@link RocketHearing} says reaches the player, from the clock the picture has too. */
final class RocketSounds {
    private static final int FADE_IN_TICKS = 4;
    /** A site the player leaves behind dies away over two seconds instead of being cut. */
    private static final float LEFT_BEHIND_STEP = 1 / 40F;
    /** A loop the game would not play, as with the volume at zero, is asked for again this much later. */
    private static final int RETRY_TICKS = 20;
    private static final double LEVER = 0.05;

    private static final Map<Playing, LoopSound> loops = new HashMap<>();

    private record Playing(RocketView site, RocketCues.Loop loop) {
    }

    private RocketSounds() {
    }

    static void play(RocketView site, double before, boolean isNewTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        if (before < LEVER && site.seconds >= LEVER && site.seconds < 1) {
            Vec3 lever = site.toWorld(0, 3, 9.5);
            level.playLocalSound(lever.x, lever.y, lever.z, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, 0.6F, false);
        }
        if (!isNewTick) {
            return;
        }
        for (RocketCues.Cue cue : site.hearing.listen(site, mc.gameRenderer.getMainCamera().getPosition(), RocketCamera.active())) {
            mc.getSoundManager().play(new CueSound(site, cue));
        }
        for (RocketCues.Loop loop : RocketCues.LOOPS) {
            Heard heard = site.hearing.of(loop.from());
            if (heard != null && loop.volume().at(site.timing, heard) > 0) {
                keepPlaying(new Playing(site, loop), level);
            }
        }
    }

    private static void keepPlaying(Playing playing, ClientLevel level) {
        SoundManager sounds = Minecraft.getInstance().getSoundManager();
        LoopSound sound = loops.get(playing);
        if (sound != null && (level.getGameTime() - sound.askedAt < RETRY_TICKS && !sound.isStopped() || sounds.isActive(sound))) {
            return;
        }
        loops.values().removeIf(old -> !sounds.isActive(old));
        sound = new LoopSound(playing, level);
        loops.put(playing, sound);
        sounds.play(sound);
    }

    /** One sound of a moment, which stays with the part it comes from. */
    private static final class CueSound extends AbstractTickableSoundInstance implements FarSound {
        private final RocketView site;
        private final RocketCues.From from;

        CueSound(RocketView site, RocketCues.Cue cue) {
            super(ModSounds.get(cue.sound()), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.site = site;
            from = cue.from();
            volume = cue.volume();
            pitch = cue.pitch();
            tick();
        }

        @Override
        public void tick() {
            Heard heard = site.hearing.of(from);
            if (heard != null) {
                x = heard.at().x;
                y = heard.at().y;
                z = heard.at().z;
            }
        }
    }

    private static final class LoopSound extends FadingSound implements FarSound {
        private final Playing playing;
        private final ClientLevel level;
        private final long askedAt;
        private Vec3 at = Vec3.ZERO;

        LoopSound(Playing playing, ClientLevel level) {
            super(ModSounds.get(playing.loop().sound()), true, FADE_IN_TICKS);
            this.playing = playing;
            this.level = level;
            askedAt = level.getGameTime();
            pitch = wantedPitch();
            moveTo(position());
        }

        private Heard heard() {
            return playing.site().hearing.of(playing.loop().from());
        }

        private boolean isLeftBehind() {
            return !RocketClient.sites().contains(playing.site()) && !FarLaunches.shown().contains(playing.site());
        }

        @Override
        protected float wantedVolume() {
            return isLeftBehind() || heard() == null ? 0 : playing.loop().volume().at(playing.site().timing, heard());
        }

        @Override
        protected float downStep() {
            return isLeftBehind() && Minecraft.getInstance().level == level ? LEFT_BEHIND_STEP : super.downStep();
        }

        @Override
        protected float wantedPitch() {
            return heard() == null ? pitch : playing.loop().pitch().at(playing.site().timing, heard());
        }

        @Override
        protected Vec3 position() {
            if (heard() != null) {
                at = heard().at();
            }
            return at;
        }
    }
}
