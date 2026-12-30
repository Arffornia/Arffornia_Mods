package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.ritual.AbstractRitual;
import com.hollingsworth.arsnouveau.api.ritual.ConjureBiomeRitual;
import com.hollingsworth.arsnouveau.api.ritual.StructureRitual;
import com.hollingsworth.arsnouveau.common.ritual.RitualHarvest;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rituals follow the claim rule for machines ({@link MachineClaims}): out of reach they see bedrock, which none of them touches. */
@Mixin({ConjureBiomeRitual.class, StructureRitual.class, RitualHarvest.class})
abstract class RitualBlocksMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState arffornia$staysOutOfClaims(Level level, BlockPos pos, Operation<BlockState> original) {
        return MachineClaims.mayReach(level, ((AbstractRitual) (Object) this).getPos(), pos) ? original.call(level, pos) : Blocks.BEDROCK.defaultBlockState();
    }
}
