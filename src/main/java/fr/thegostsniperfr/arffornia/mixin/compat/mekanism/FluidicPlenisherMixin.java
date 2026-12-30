package fr.thegostsniperfr.arffornia.mixin.compat.mekanism;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import mekanism.common.tile.machine.TileEntityFluidicPlenisher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The fluidic plenisher follows the claim rule for machines ({@link MachineClaims}). */
@Mixin(TileEntityFluidicPlenisher.class)
abstract class FluidicPlenisherMixin {
    @ModifyReturnValue(method = "canReplace", at = @At("RETURN"))
    private boolean arffornia$staysOutOfClaims(boolean canReplace, BlockPos pos, boolean checkNodes, boolean isPathfinding) {
        TileEntityFluidicPlenisher plenisher = (TileEntityFluidicPlenisher) (Object) this;
        return canReplace && MachineClaims.mayReach(plenisher.getLevel(), GlobalPos.of(plenisher.getLevel().dimension(), plenisher.getBlockPos()), plenisher.getOwnerUUID(), pos, pos);
    }
}
