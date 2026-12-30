package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.common.block.tile.MycelialSourcelinkTile;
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

import java.util.stream.Stream;

/** The mycelial sourcelink grows mushrooms and turns the dirt around it into mycelium. */
@Mixin(MycelialSourcelinkTile.class)
abstract class MycelialSourcelinkMixin {
    @WrapOperation(method = "getBlockInArea", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;betweenClosedStream(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/util/stream/Stream;"))
    private Stream<BlockPos> arffornia$looksOutsideClaims(BlockPos from, BlockPos to, Operation<Stream<BlockPos>> original) {
        BlockEntity sourcelink = (BlockEntity) (Object) this;
        return original.call(from, to).filter(pos -> MachineClaims.mayReach(sourcelink.getLevel(), sourcelink.getBlockPos(), pos));
    }

    @WrapOperation(method = "doRandomAction", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState arffornia$growsOutsideClaims(Level level, BlockPos pos, Operation<BlockState> original) {
        return MachineClaims.mayReach(level, ((BlockEntity) (Object) this).getBlockPos(), pos) ? original.call(level, pos) : Blocks.BEDROCK.defaultBlockState();
    }
}
