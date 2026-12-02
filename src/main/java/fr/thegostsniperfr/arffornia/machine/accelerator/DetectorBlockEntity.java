package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A formed accelerator detector (spec 022): a 5x5x5 structure whose core sits on the beam, in the middle of a hole
 * through the structure. A ring segment whose line passes through the core carries the detector. It never ticks; the
 * Injector drives it.
 */
public class DetectorBlockEntity extends MultiblockMachineBlockEntity {
    public DetectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ACCELERATOR_DETECTOR_BE.get(), MachineTypes.SPECTROMETER, pos, state);
    }

    public boolean isFormed() {
        return !parts().isEmpty();
    }

    @Override
    public void serverTick(ServerLevel level) {
    }
}
