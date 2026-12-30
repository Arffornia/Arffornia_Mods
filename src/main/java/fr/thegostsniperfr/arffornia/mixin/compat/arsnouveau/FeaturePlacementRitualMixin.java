package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.ritual.FeaturePlacementRitual;
import com.hollingsworth.arsnouveau.api.ritual.features.IPlaceableFeature;
import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forestation and flowering. A big tree also takes the blocks north and east of its place. */
@Mixin(FeaturePlacementRitual.class)
abstract class FeaturePlacementRitualMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hollingsworth/arsnouveau/api/ritual/features/IPlaceableFeature;onPlace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lcom/hollingsworth/arsnouveau/api/ritual/FeaturePlacementRitual;Lcom/hollingsworth/arsnouveau/common/block/tile/RitualBrazierTile;)Z"))
    private boolean arffornia$staysOutOfClaims(IPlaceableFeature feature, Level level, BlockPos pos, FeaturePlacementRitual ritual, RitualBrazierTile brazier,
                                               Operation<Boolean> original) {
        return MachineClaims.mayReach(level, GlobalPos.of(level.dimension(), brazier.getBlockPos()), null, pos, pos.north().east())
                && original.call(feature, level, pos, ritual, brazier);
    }
}
