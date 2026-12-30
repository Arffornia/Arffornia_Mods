package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.common.entity.AmethystGolem;
import com.hollingsworth.arsnouveau.common.entity.goal.amethyst_golem.HarvestClusterGoal;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import fr.thegostsniperfr.arffornia.station.StationGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The golem harvests as a player no team knows, so claims refuse it even at home. It follows the claim rule for machines
 * ({@link MachineClaims}) from its home instead.
 */
@Mixin(HarvestClusterGoal.class)
abstract class HarvestClusterGoalMixin {
    @Shadow
    public AmethystGolem golem;

    @WrapOperation(method = "harvest", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState arffornia$staysOutOfClaims(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
        boolean open = MachineClaims.mayReach(level, golem.getHome(), pos) && !StationGuards.protects(level, pos);
        return open ? original.call(level, pos) : Blocks.AIR.defaultBlockState();
    }

    @WrapOperation(method = "harvest", at = @At(value = "INVOKE",
            target = "Lcom/hollingsworth/arsnouveau/api/util/BlockUtil;destroyBlockSafely(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean arffornia$takesTheCluster(Level level, BlockPos pos, boolean drop, LivingEntity breaker, Operation<Boolean> original) {
        return level.destroyBlock(pos, drop);
    }
}
