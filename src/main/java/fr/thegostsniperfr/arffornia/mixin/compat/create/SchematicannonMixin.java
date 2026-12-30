package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltPart;
import com.simibubi.create.content.schematics.SchematicPrinter;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The schematicannon follows the claim rule for machines ({@link MachineClaims}). */
@Mixin(SchematicannonBlockEntity.class)
abstract class SchematicannonMixin {
    @ModifyReturnValue(method = "shouldPlace", at = @At("RETURN"))
    private boolean arffornia$staysOutOfClaims(boolean shouldPlace, BlockPos pos, BlockState state, BlockEntity blockEntity,
                                               BlockState toReplace, BlockState toReplaceOther, boolean isNormalCube) {
        BlockEntity cannon = (BlockEntity) (Object) this;
        return shouldPlace && MachineClaims.mayReach(cannon.getLevel(), cannon.getBlockPos(), pos)
                && MachineClaims.mayReach(cannon.getLevel(), cannon.getBlockPos(), arffornia$farEnd(pos, state, blockEntity));
    }

    /** Entities are launched without going through {@code shouldPlace}. */
    @WrapOperation(method = "tickPrinter", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/schematics/SchematicPrinter;shouldPlaceCurrent(Lnet/minecraft/world/level/Level;Lcom/simibubi/create/content/schematics/SchematicPrinter$PlacementPredicate;)Z"))
    private boolean arffornia$launchesOutsideClaims(SchematicPrinter printer, Level level, SchematicPrinter.PlacementPredicate predicate, Operation<Boolean> original) {
        return original.call(printer, level, predicate)
                && MachineClaims.mayReach(level, ((BlockEntity) (Object) this).getBlockPos(), printer.getCurrentTarget());
    }

    /** Belts and beds are placed whole, from their first block. */
    @Unique
    private static BlockPos arffornia$farEnd(BlockPos pos, BlockState state, BlockEntity blockEntity) {
        if (blockEntity instanceof BeltBlockEntity belt && state.getBlock() instanceof BeltBlock) {
            Direction facing = state.getValue(BeltBlock.HORIZONTAL_FACING);
            return pos.relative(state.getValue(BeltBlock.PART) == BeltPart.END ? facing.getOpposite() : facing, Math.max(0, belt.beltLength - 1));
        }
        return state.getBlock() instanceof BedBlock ? pos.relative(BedBlock.getConnectedDirection(state)) : pos;
    }
}
