package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.contraptions.mounted.CartAssemblerBlock;
import com.simibubi.create.content.contraptions.mounted.CartAssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cart is taken apart by the assembler it stands on. Where its blocks may not all land, it stays whole. */
@Mixin(CartAssemblerBlockEntity.class)
abstract class CartAssemblerMixin {
    @Inject(method = "disassemble", at = @At("HEAD"), cancellable = true)
    private void arffornia$landsOutsideClaims(Level level, BlockPos assembler, AbstractMinecart cart, CallbackInfo ci) {
        if (!(cart.getFirstPassenger() instanceof OrientedContraptionEntity entity) || !(entity.getContraption() instanceof MachineOrigin contraption)) {
            return;
        }
        float yaw = entity.yaw;
        if (entity.getCouplingId() == null) {
            entity.yaw = CartAssemblerBlock.getHorizontalDirection(level.getBlockState(assembler)).toYRot();
        }
        contraption.arffornia$setLanding(GlobalPos.of(level.dimension(), assembler));
        if (!contraption.arffornia$mayLand(level, ((ContraptionEntityAccessor) entity).arffornia$landingPlace())) {
            entity.yaw = yaw;
            contraption.arffornia$setLanding(null);
            ci.cancel();
        }
    }

    /** Create leaves some carts alone, such as the second of a coupled pair: they stay on their rails with their contraption. */
    @Inject(method = "disassemble", at = @At("RETURN"))
    private void arffornia$forgetLanding(Level level, BlockPos assembler, AbstractMinecart cart, CallbackInfo ci) {
        if (cart.getFirstPassenger() instanceof OrientedContraptionEntity entity && entity.getContraption() instanceof MachineOrigin contraption) {
            contraption.arffornia$setLanding(null);
        }
    }
}
