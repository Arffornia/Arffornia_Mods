package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.entity.TinyTNTPrimedEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tiny TNT follows the explosion setting of the claims around it. */
@Mixin(TinyTNTPrimedEntity.class)
abstract class TinyTntMixin {
    private static final int BLAST_REACH = 3;

    @ModifyExpressionValue(method = "explode", at = @At(value = "INVOKE", target = "Lappeng/core/AEConfig;isTinyTntBlockDamageEnabled()Z"))
    private boolean arffornia$sparesClaims(boolean breaksBlocks) {
        Entity tnt = (Entity) (Object) this;
        return breaksBlocks && MachineClaims.mayExplode(tnt.level(), tnt.blockPosition(), BLAST_REACH);
    }
}
