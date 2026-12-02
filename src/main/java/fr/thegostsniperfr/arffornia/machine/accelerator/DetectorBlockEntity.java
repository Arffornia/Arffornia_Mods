package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * A formed accelerator detector (spec 022): a 5x5x5 structure whose core sits on the beam, in the middle of a hole
 * through the structure. A ring segment whose line passes through the core carries the detector. It never ticks; the
 * Injector drives it.
 */
public class DetectorBlockEntity extends MultiblockMachineBlockEntity {
    public DetectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ACCELERATOR_DETECTOR_BE.get(), MachineTypes.DETECTOR, pos, state);
    }

    public boolean isFormed() {
        return !parts().isEmpty();
    }

    @Override
    public void serverTick(ServerLevel level) {
    }

    /** Whether this detector is of the type {@code detector} names, e.g. {@code arffornia:spectrometer}. */
    public boolean detects(ResourceLocation detector) {
        return BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).equals(detector);
    }

    /** Whether one collision's results fit in the output. */
    public boolean fits(List<ItemStack> results) {
        int slot = type().layout().outputSlot(0);
        for (ItemStack result : results) {
            if (!items().insertItem(slot, result.copy(), true).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Takes one collision's results into the output; the caller checked they fit. */
    void collect(List<ItemStack> results) {
        int slot = type().layout().outputSlot(0);
        results.forEach(result -> items().insertItem(slot, result.copy(), false));
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }
}
