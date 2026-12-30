package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The schematicannon follows the claim rule for machines ({@link MachineClaims}). */
@Mixin(SchematicannonBlockEntity.class)
abstract class SchematicannonMixin {
    @ModifyReturnValue(method = "shouldPlace", at = @At("RETURN"))
    private boolean arffornia$staysOutOfClaims(boolean shouldPlace, BlockPos pos, BlockState state, BlockEntity blockEntity,
                                               BlockState toReplace, BlockState toReplaceOther, boolean isNormalCube) {
        BlockEntity cannon = (BlockEntity) (Object) this;
        return shouldPlace && MachineClaims.mayReach(cannon.getLevel(), cannon.getBlockPos(), pos);
    }
}
