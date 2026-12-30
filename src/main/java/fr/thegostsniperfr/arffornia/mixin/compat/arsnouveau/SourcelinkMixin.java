package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.common.block.tile.MycelialSourcelinkTile;
import com.hollingsworth.arsnouveau.common.block.tile.VolcanicSourcelinkTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Two sourcelinks turn the blocks around them into lava or mycelium. */
@Mixin({MycelialSourcelinkTile.class, VolcanicSourcelinkTile.class})
abstract class SourcelinkMixin {
    @WrapOperation(method = "doRandomAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean arffornia$staysOutOfClaims(Level level, BlockPos pos, BlockState state, Operation<Boolean> original) {
        return MachineClaims.mayReach(level, ((BlockEntity) (Object) this).getBlockPos(), pos) && original.call(level, pos, state);
    }
}
