package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Drills and saws follow the claim rule for machines ({@link MachineClaims}). */
@Mixin(BlockBreakingKineticBlockEntity.class)
abstract class BlockBreakingKineticMixin {
    @Shadow
    protected BlockPos breakingPos;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/base/BlockBreakingKineticBlockEntity;canBreak(Lnet/minecraft/world/level/block/state/BlockState;F)Z"))
    private boolean arffornia$staysOutOfClaims(BlockBreakingKineticBlockEntity machine, BlockState state, float hardness, Operation<Boolean> original) {
        BlockEntity self = (BlockEntity) (Object) this;
        return original.call(machine, state, hardness) && MachineClaims.mayReach(self.getLevel(), self.getBlockPos(), breakingPos);
    }
}
