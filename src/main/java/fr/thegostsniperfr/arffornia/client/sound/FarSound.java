package fr.thegostsniperfr.arffornia.client.sound;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.mixin.ChannelAccessor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.EXTEfx;

/** A sound that carries far: the air takes its highs away with the distance, on top of the game's fading. */
public interface FarSound {
    /** Times what real air takes: about 3 dB of the highs at 20 blocks and 23 dB at 150. */
    float AIR = 3;

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
    final class Muffling {
        private Muffling() {
        }

        /** Runs on the sound thread. OpenAL then follows the distance by itself while the sound or the listener moves. */
        @SubscribeEvent
        static void onSource(PlaySoundSourceEvent event) {
            if (event.getSound() instanceof FarSound) {
                AL10.alSourcef(((ChannelAccessor) event.getChannel()).arffornia$source(), EXTEfx.AL_AIR_ABSORPTION_FACTOR, AIR);
            }
        }
    }
}
