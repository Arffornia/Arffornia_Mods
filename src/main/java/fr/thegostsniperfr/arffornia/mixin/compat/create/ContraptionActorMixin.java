package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.actors.psi.PortableStorageInterfaceMovement;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The working parts of a contraption follow the claim rule for machines ({@link MachineClaims}). */
@Mixin(AbstractContraptionEntity.class)
abstract class ContraptionActorMixin {
    @WrapOperation(method = "tickActors", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/api/behaviour/movement/MovementBehaviour;visitNewPosition(Lcom/simibubi/create/content/contraptions/behaviour/MovementContext;Lnet/minecraft/core/BlockPos;)V"))
    private void arffornia$staysOutOfClaims(MovementBehaviour actor, MovementContext context, BlockPos pos, Operation<Void> original) {
        // The storage interface only connects: it changes no block.
        if (actor instanceof PortableStorageInterfaceMovement
                || MachineClaims.mayReach(context.world, ((MachineOrigin) context.contraption).arffornia$origin(context.world), pos)) {
            original.call(actor, context, pos);
        }
    }
}
