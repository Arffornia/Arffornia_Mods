package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.kinetics.saw.TreeCutter;
import fr.thegostsniperfr.arffornia.compat.create.SawnTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SawBlockEntity.class)
abstract class SawBlockMixin {
    @WrapOperation(method = "onBlockBroken", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/saw/TreeCutter;findTree(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lcom/simibubi/create/content/kinetics/saw/TreeCutter$Tree;"))
    private TreeCutter.Tree arffornia$staysOutOfClaims(BlockGetter getter, BlockPos cut, BlockState state, Operation<TreeCutter.Tree> original) {
        BlockEntity saw = (BlockEntity) (Object) this;
        return SawnTree.outsideClaims(original.call(getter, cut, state), saw.getLevel(), GlobalPos.of(saw.getLevel().dimension(), saw.getBlockPos()));
    }
}
