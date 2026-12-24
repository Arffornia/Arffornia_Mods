package fr.thegostsniperfr.arffornia.sound;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

public final class ModSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Arffornia.MODID);
    private static final Map<ArfSound, DeferredHolder<SoundEvent, SoundEvent>> HOLDERS = new EnumMap<>(ArfSound.class);
    /** The one sound the server plays: it tells players as far as {@code sounds.json} lets them hear it. */
    private static final float CLUNK_RANGE = 32;

    static {
        for (ArfSound sound : ArfSound.values()) {
            HOLDERS.put(sound, SOUNDS.register(sound.path(), id -> sound == ArfSound.DELIVERY_CLUNK
                    ? SoundEvent.createFixedRangeEvent(id, CLUNK_RANGE) : SoundEvent.createVariableRangeEvent(id)));
        }
    }

    private ModSounds() {
    }

    public static SoundEvent get(ArfSound sound) {
        return HOLDERS.get(sound).get();
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
