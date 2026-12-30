package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.MountedStorageManager;
import com.simibubi.create.content.contraptions.StructureTransform;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.Container;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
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
        IItemHandler contents = storage.getAllItemStorages().get(block.pos());
        if (contents == null && block.nbt() != null) {
            BlockEntity machine = BlockEntity.loadStatic(pos, block.state(), block.nbt(), level.registryAccess());
            if (machine instanceof Container container) {
                contents = new InvWrapper(container);
            } else if (machine instanceof SmartBlockEntity) {
                contents = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, block.state(), machine, null);
            }
        }
        if (contents != null) {
            for (int slot = 0; slot < contents.getSlots(); slot++) {
                Block.popResource(level, pos, contents.getStackInSlot(slot).copy());
            }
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
