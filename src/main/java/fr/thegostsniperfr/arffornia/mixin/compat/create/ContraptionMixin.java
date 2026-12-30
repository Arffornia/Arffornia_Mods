package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorage;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.MountedStorageManager;
import com.simibubi.create.content.contraptions.StructureTransform;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/** Contraptions follow the claim rule for machines ({@link MachineClaims}). */
@Mixin(Contraption.class)
abstract class ContraptionMixin implements MachineOrigin {
    @Unique
    private static final String ARFFORNIA_ORIGIN = "arffornia:origin";

    @Unique
    @Nullable
    private GlobalPos arffornia$origin;

    @Unique
    @Nullable
    private GlobalPos arffornia$landing;

    @Shadow
    public BlockPos anchor;

    @Shadow
    protected Map<BlockPos, StructureBlockInfo> blocks;

    @Shadow
    protected MountedStorageManager storage;

    @ModifyReturnValue(method = "movementAllowed", at = @At("RETURN"))
    private boolean arffornia$staysOutOfClaims(boolean allowed, BlockState state, Level level, BlockPos pos) {
        return allowed && MachineClaims.mayReach(level, arffornia$origin(level), pos);
    }

    /** -1 is what Create reads as "occupied by an unbreakable block": it drops the piece as an item instead. */
    @WrapOperation(method = "addBlocksToWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroySpeed(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float arffornia$landsOutsideClaims(BlockState there, BlockGetter getter, BlockPos target, Operation<Float> original) {
        return getter instanceof Level level && !arffornia$mayLand(level, target) ? -1.0F : original.call(there, getter, target);
    }

    /** Create drops the block alone: what it held would be lost. */
    @Inject(method = "addBlocksToWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
    private void arffornia$dropContents(Level level, StructureTransform transform, CallbackInfo ci, @Local StructureBlockInfo block) {
        BlockPos pos = transform.apply(block.pos());
        MountedItemStorage mounted = storage.getAllItemStorages().get(block.pos());
        if (mounted != null) {
            for (int slot = 0; slot < mounted.getSlots(); slot++) {
                Block.popResource(level, pos, mounted.getStackInSlot(slot).copy());
                mounted.setStackInSlot(slot, ItemStack.EMPTY);
            }
        } else if (block.nbt() != null && BlockEntity.loadStatic(pos, block.state(), block.nbt(), level.registryAccess()) instanceof Container container) {
            Containers.dropContents(level, pos, container);
        }
    }

    @Unique
    private boolean arffornia$mayLand(Level level, BlockPos target) {
        return arffornia$origin == null || MachineClaims.mayReach(level, arffornia$landing != null ? arffornia$landing : arffornia$origin, target);
    }

    @Override
    public boolean arffornia$mayLand(Level level, StructureTransform transform) {
        return blocks.keySet().stream().allMatch(local -> arffornia$mayLand(level, transform.apply(local)));
    }

    @Override
    public void arffornia$setLanding(GlobalPos machine) {
        arffornia$landing = machine;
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
