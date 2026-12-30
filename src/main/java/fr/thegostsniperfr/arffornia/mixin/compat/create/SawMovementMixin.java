package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.kinetics.saw.SawMovementBehaviour;
import com.simibubi.create.content.kinetics.saw.TreeCutter;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import fr.thegostsniperfr.arffornia.compat.create.SawnTree;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SawMovementBehaviour.class)
abstract class SawMovementMixin {
    @WrapOperation(method = "onBlockBroken", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/saw/TreeCutter;findTree(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lcom/simibubi/create/content/kinetics/saw/TreeCutter$Tree;"))
    private TreeCutter.Tree arffornia$staysOutOfClaims(BlockGetter getter, BlockPos cut, BlockState state, Operation<TreeCutter.Tree> original,
                                                  @Local(argsOnly = true) MovementContext context) {
        return SawnTree.outsideClaims(original.call(getter, cut, state), context.world, ((MachineOrigin) context.contraption).arffornia$origin(context.world));
    }
}
