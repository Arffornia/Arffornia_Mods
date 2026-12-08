package fr.thegostsniperfr.arffornia.client.mixin;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import fr.thegostsniperfr.arffornia.client.tutorial.CinematicBodies;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A body hidden for a tutorial cinematic gives itself away by its effect swirls: those are not spawned while it is hidden. */
@Mixin(LivingEntity.class)
abstract class LivingEntityEffectParticlesMixin {
    @WrapWithCondition(method = "tickEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean arffornia$noSwirlsWhileHidden(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        return !level.isClientSide() || !CinematicBodies.hidden((LivingEntity) (Object) this);
    }
}
