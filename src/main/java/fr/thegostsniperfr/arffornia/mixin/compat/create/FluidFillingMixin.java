package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.fluids.transfer.FluidFillingBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The hose pulley fills up to the claims it may not enter, as if a wall stood there. */
@Mixin(FluidFillingBehaviour.class)
abstract class FluidFillingMixin {
    @WrapOperation(method = "getAtPos", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState arffornia$staysOutOfClaims(Level level, BlockPos pos, Operation<BlockState> original) {
        return MachineClaims.mayReach(level, ((BlockEntityBehaviour) (Object) this).getPos(), pos) ? original.call(level, pos) : Blocks.BEDROCK.defaultBlockState();
    }
}
