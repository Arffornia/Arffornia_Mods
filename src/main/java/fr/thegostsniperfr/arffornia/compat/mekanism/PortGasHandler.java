package fr.thegostsniperfr.arffornia.compat.mekanism;

import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import org.jetbrains.annotations.Nullable;

/** The gas side of a port, resolved on every call like {@code PortFluidHandler}: an input port only fills the tank, an output port only drains it. */
final class PortGasHandler implements IChemicalHandler {
    private final MultiblockPartBlockEntity part;
    private final SideMode mode;

    PortGasHandler(MultiblockPartBlockEntity part, SideMode mode) {
        this.part = part;
        this.mode = mode;
    }

    @Nullable
    private IChemicalTank tank() {
        MultiblockMachineBlockEntity machine = part.isRemoved() ? null : part.machine();
        return machine != null ? machine.getData(MekanismCompat.GAS_TANK) : null;
    }

    @Override
    public int getChemicalTanks() {
        return tank() != null ? 1 : 0;
    }

    @Override
    public ChemicalStack getChemicalInTank(int index) {
        IChemicalTank tank = tank();
        return tank != null ? tank.getStack() : ChemicalStack.EMPTY;
    }

    /** Does nothing: it would let a caller past the direction of the port. */
    @Override
    public void setChemicalInTank(int index, ChemicalStack stack) {
    }

    @Override
    public long getChemicalTankCapacity(int index) {
        IChemicalTank tank = tank();
        return tank != null ? tank.getCapacity() : 0;
    }

    @Override
    public boolean isValid(int index, ChemicalStack stack) {
        IChemicalTank tank = tank();
        return tank != null && mode.allowsInsert() && tank.isValid(stack);
    }

    @Override
    public ChemicalStack insertChemical(int index, ChemicalStack stack, Action action) {
        IChemicalTank tank = tank();
        return tank != null && mode.allowsInsert() ? tank.insert(stack, action, AutomationType.EXTERNAL) : stack;
    }

    @Override
    public ChemicalStack extractChemical(int index, long amount, Action action) {
        IChemicalTank tank = tank();
        return tank != null && mode.allowsExtract() ? tank.extract(amount, action, AutomationType.EXTERNAL) : ChemicalStack.EMPTY;
    }
}
