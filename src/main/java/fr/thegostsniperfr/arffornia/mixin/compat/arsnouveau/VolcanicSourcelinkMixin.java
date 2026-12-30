package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.common.block.tile.VolcanicSourcelinkTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The volcanic sourcelink turns the stone under it into magma and lava. */
@Mixin(VolcanicSourcelinkTile.class)
abstract class VolcanicSourcelinkMixin {
    @WrapOperation(method = {"getBlockInArea", "getTagInArea"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState arffornia$looksOutsideClaims(Level level, BlockPos pos, Operation<BlockState> original) {
        return MachineClaims.mayReach(level, ((BlockEntity) (Object) this).getBlockPos(), pos) ? original.call(level, pos) : Blocks.BEDROCK.defaultBlockState();
    }
}
