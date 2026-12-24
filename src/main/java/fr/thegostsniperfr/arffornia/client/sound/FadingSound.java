package fr.thegostsniperfr.arffornia.client.sound;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A sound of the world that asks every tick how loud it should be, moves there in small steps, and ends once it reaches silence. */
public abstract class FadingSound extends AbstractTickableSoundInstance {
    private static final float DOWN_STEP = 0.2F;
    private final float upStep;

    protected FadingSound(SoundEvent sound, boolean looping, int fadeInTicks) {
        super(sound, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.looping = looping;
        delay = 0;
        volume = 0;
        upStep = 1F / Math.max(1, fadeInTicks);
    }

    /** 0 for a sound that has no reason to be heard any more. */
    protected abstract float wantedVolume();

    protected abstract Vec3 position();

    protected float wantedPitch() {
        return 1;
    }

    /** How much of the full volume it may lose in a tick. */
    protected float downStep() {
        return DOWN_STEP;
    }

    @Override
    public final boolean canStartSilent() {
        return true;
    }

    @Override
    public final void tick() {
        float wanted = wantedVolume();
        volume = Mth.clamp(wanted, volume - downStep(), volume + upStep);
        if (wanted <= 0 && volume <= 0) {
            stop();
            return;
        }
        pitch = wantedPitch();
        moveTo(position());
    }

    protected final void moveTo(Vec3 at) {
        x = at.x;
        y = at.y;
        z = at.z;
    }
}
