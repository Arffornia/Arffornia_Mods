package fr.thegostsniperfr.arffornia.sound;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Synthesised in Arffornia_Assets {@code tools/sounds}; how far each carries is in {@code sounds.json}. */
public final class ModSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Arffornia.MODID);
    /** The server tells players this far away, as far as {@code sounds.json} lets them hear it. */
    private static final float CLUNK_RANGE = 32;

    public static final DeferredHolder<SoundEvent, SoundEvent> DELIVERY_CLUNK = SOUNDS.register("rocket.delivery_clunk",
            id -> SoundEvent.createFixedRangeEvent(id, CLUNK_RANGE));
    public static final DeferredHolder<SoundEvent, SoundEvent> PUMP_LOOP = register("rocket.pump_loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> VENT = register("rocket.vent");
    public static final DeferredHolder<SoundEvent, SoundEvent> COUNTDOWN_TICK = register("rocket.countdown_tick");
    public static final DeferredHolder<SoundEvent, SoundEvent> HORN = register("rocket.horn");
    public static final DeferredHolder<SoundEvent, SoundEvent> IGNITION = register("rocket.ignition");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_NEAR = register("rocket.roar_near");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_DEEP = register("rocket.roar_deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_CRACKLE = register("rocket.roar_crackle");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_FAR = register("rocket.roar_far");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEPARATION = register("rocket.separation");
    public static final DeferredHolder<SoundEvent, SoundEvent> SONIC_KNOCK = register("rocket.sonic_knock");
    public static final DeferredHolder<SoundEvent, SoundEvent> RELIGHT = register("rocket.relight");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARMS_MOVE = register("rocket.arms_move");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARMS_CLOSE = register("rocket.arms_close");
    public static final DeferredHolder<SoundEvent, SoundEvent> METAL_CATCH = register("rocket.metal_catch");
    public static final DeferredHolder<SoundEvent, SoundEvent> COOLDOWN_TICKS = register("rocket.cooldown_ticks");

    public static final Machine SMELTER = machine("smelter");
    public static final Machine ASSEMBLER = machine("assembler");

    /** What a machine sounds like at rest, when it begins, while it works and when it ends. */
    public record Machine(DeferredHolder<SoundEvent, SoundEvent> idle, DeferredHolder<SoundEvent, SoundEvent> start,
                          DeferredHolder<SoundEvent, SoundEvent> working, DeferredHolder<SoundEvent, SoundEvent> stop) {
    }

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, (ResourceLocation id) -> SoundEvent.createVariableRangeEvent(id));
    }

    private static Machine machine(String name) {
        return new Machine(register("machine." + name + "_idle"), register("machine." + name + "_start"),
                register("machine." + name + "_working"), register("machine." + name + "_stop"));
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
