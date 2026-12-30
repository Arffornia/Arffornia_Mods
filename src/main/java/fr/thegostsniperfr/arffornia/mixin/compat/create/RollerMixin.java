package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.contraptions.actors.roller.RollerMovementBehaviour;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The roller follows the claim rule for machines ({@link MachineClaims}) over its whole width. */
@Mixin(RollerMovementBehaviour.class)
abstract class RollerMixin {
    @ModifyReturnValue(method = "testBreakerTarget", at = @At("RETURN"))
    private boolean arffornia$breaksWhereItMay(boolean breaks, MovementContext context, BlockPos target, int columnY) {
        return breaks && arffornia$mayReach(context, target);
    }

    /** An unloaded target is what Create already refuses to pave. */
    @WrapOperation(method = "tryFill", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isLoaded(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean arffornia$pavesWhereItMay(Level level, BlockPos target, Operation<Boolean> original, @Local(argsOnly = true) MovementContext context) {
        return original.call(level, target) && arffornia$mayReach(context, target);
    }

    @Unique
    private static boolean arffornia$mayReach(MovementContext context, BlockPos target) {
        return MachineClaims.mayReach(context.world, ((MachineOrigin) context.contraption).arffornia$origin(context.world), target);
    }
}
