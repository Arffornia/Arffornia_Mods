package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.ritual.AbstractRitual;
import com.hollingsworth.arsnouveau.common.ritual.RitualAwakening;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The budding amethyst it wakes: for trees the ritual already asks before breaking. */
@Mixin(RitualAwakening.class)
abstract class RitualAwakeningMixin {
    @WrapOperation(method = "findTargets", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState arffornia$staysOutOfClaims(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
        return MachineClaims.mayReach(level, ((AbstractRitual) (Object) this).getPos(), pos) ? original.call(level, pos) : Blocks.BEDROCK.defaultBlockState();
    }
}
