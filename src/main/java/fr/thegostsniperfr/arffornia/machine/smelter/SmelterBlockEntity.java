package fr.thegostsniperfr.arffornia.machine.smelter;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The formed Smelter. Built with a fluid output port in place of a brick, it keeps what it distils, such as wood tar (spec 028). */
public class SmelterBlockEntity extends MultiblockMachineBlockEntity {
    public static final int FLUID_CAPACITY = 4_000;

    public SmelterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SMELTER_BE.get(), MachineTypes.SMELTER, pos, state);
    }

    @Override
    protected int fluidOutputCapacity() {
        return FLUID_CAPACITY;
    }

    /** 2 is the coal-fired Smelter; the one before took an energy port. */
    @Override
    protected int layoutVersion() {
        return 2;
    }
}
