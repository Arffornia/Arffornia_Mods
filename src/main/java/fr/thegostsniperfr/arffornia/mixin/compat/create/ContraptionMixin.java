package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.station.GlobalStation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Contraptions follow the claim rule for machines ({@link MachineClaims}). */
@Mixin(Contraption.class)
abstract class ContraptionMixin {
    @Shadow
    public BlockPos anchor;

    @Shadow
    public AbstractContraptionEntity entity;

    @ModifyReturnValue(method = "movementAllowed", at = @At("RETURN"))
    private boolean arffornia$staysOutOfClaims(boolean allowed, BlockState state, Level level, BlockPos pos) {
        return allowed && MachineClaims.mayReach(level, anchor, pos);
    }

    /** -1 is what Create reads as "occupied by an unbreakable block": it drops the piece as an item instead. */
    @WrapOperation(method = "addBlocksToWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroySpeed(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float arffornia$landsOutsideClaims(BlockState there, BlockGetter getter, BlockPos target, Operation<Float> original) {
        return getter instanceof Level level && !MachineClaims.mayReach(level, arffornia$source(), target) ? -1.0F : original.call(there, getter, target);
    }

    /** A train is taken apart by the station it stands at, which may be far from where it was built. */
    @Unique
    private BlockPos arffornia$source() {
        if (entity instanceof CarriageContraptionEntity carriage && carriage.getCarriage() != null) {
            GlobalStation station = carriage.getCarriage().train.getCurrentStation();
            if (station != null) {
                return station.getBlockEntityPos();
            }
        }
        return anchor;
    }
}
