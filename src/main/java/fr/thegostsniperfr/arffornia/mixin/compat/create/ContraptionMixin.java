package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.station.GlobalStation;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Contraptions follow the claim rule for machines ({@link MachineClaims}). */
@Mixin(Contraption.class)
abstract class ContraptionMixin implements MachineOrigin {
    @Unique
    private static final String ARFFORNIA_ORIGIN = "arffornia:origin";

    @Unique
    @Nullable
    private GlobalPos arffornia$origin;

    @Shadow
    public BlockPos anchor;

    @Shadow
    public AbstractContraptionEntity entity;

    @ModifyReturnValue(method = "movementAllowed", at = @At("RETURN"))
    private boolean arffornia$staysOutOfClaims(boolean allowed, BlockState state, Level level, BlockPos pos) {
        return allowed && MachineClaims.mayReach(level, arffornia$origin(level), pos);
    }

    /** -1 is what Create reads as "occupied by an unbreakable block": it drops the piece as an item instead. */
    @WrapOperation(method = "addBlocksToWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroySpeed(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float arffornia$landsOutsideClaims(BlockState there, BlockGetter getter, BlockPos target, Operation<Float> original) {
        return getter instanceof Level level && !MachineClaims.mayReach(level, arffornia$source(level), target) ? -1.0F : original.call(there, getter, target);
    }

    /** A train is taken apart by the station it stands at, which may be far from where it was built. */
    @Unique
    private GlobalPos arffornia$source(Level level) {
        if (entity instanceof CarriageContraptionEntity carriage && carriage.getCarriage() != null) {
            GlobalStation station = carriage.getCarriage().train.getCurrentStation();
            if (station != null) {
                return GlobalPos.of(level.dimension(), station.getBlockEntityPos());
            }
        }
        return arffornia$origin(level);
    }

    @Override
    public GlobalPos arffornia$origin(Level level) {
        return arffornia$origin != null ? arffornia$origin : GlobalPos.of(level.dimension(), anchor);
    }

    @Override
    public void arffornia$setOrigin(GlobalPos origin) {
        arffornia$origin = origin;
    }

    @ModifyReturnValue(method = "writeNBT", at = @At("RETURN"))
    private CompoundTag arffornia$saveOrigin(CompoundTag tag, HolderLookup.Provider registries, boolean spawnPacket) {
        if (arffornia$origin != null && !spawnPacket) {
            GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, arffornia$origin).ifSuccess(origin -> tag.put(ARFFORNIA_ORIGIN, origin));
        }
        return tag;
    }

    @Inject(method = "readNBT", at = @At("TAIL"))
    private void arffornia$loadOrigin(Level level, CompoundTag tag, boolean spawnData, CallbackInfo ci) {
        if (tag.contains(ARFFORNIA_ORIGIN)) {
            GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag.get(ARFFORNIA_ORIGIN)).ifSuccess(origin -> arffornia$origin = origin);
        }
    }
}
