package fr.thegostsniperfr.arffornia.particle;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class ModParticles {
    private static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES = DeferredRegister.create(Registries.PARTICLE_TYPE, Arffornia.MODID);

    /** Chimney smoke of the kilns, the look of the website hero and launcher animations. */
    public static final Supplier<SimpleParticleType> KILN_SMOKE = PARTICLE_TYPES.register("kiln_smoke", () -> new SimpleParticleType(true));

    /** The tall column over a Smelter at work. */
    public static final Supplier<SimpleParticleType> SMELTER_SMOKE = PARTICLE_TYPES.register("smelter_smoke", () -> new SimpleParticleType(true));

    private ModParticles() {
    }

    public static void register(IEventBus modEventBus) {
        PARTICLE_TYPES.register(modEventBus);
    }
}
