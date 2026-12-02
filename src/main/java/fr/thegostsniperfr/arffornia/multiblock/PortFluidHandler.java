package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.machine.SideMode;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** The fluid side of a port, resolved on every call like {@link PortItemHandler}. */
final class PortFluidHandler implements IFluidHandler {
    private final MultiblockPartBlockEntity part;
    private final SideMode mode;

    PortFluidHandler(MultiblockPartBlockEntity part, SideMode mode) {
        this.part = part;
        this.mode = mode;
    }

    @Nullable
    private IFluidHandler target() {
        MultiblockMachineBlockEntity machine = part.isRemoved() ? null : part.machine();
        return machine != null ? machine.fluidView(mode) : null;
    }

    @Override
    public int getTanks() {
        IFluidHandler target = target();
        return target != null ? target.getTanks() : 0;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        IFluidHandler target = target();
        return target != null && tank < target.getTanks() ? target.getFluidInTank(tank) : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        IFluidHandler target = target();
        return target != null && tank < target.getTanks() ? target.getTankCapacity(tank) : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        IFluidHandler target = target();
        return target != null && tank < target.getTanks() && target.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        IFluidHandler target = target();
        return target != null ? target.fill(resource, action) : 0;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        IFluidHandler target = target();
        return target != null ? target.drain(resource, action) : FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        IFluidHandler target = target();
        return target != null ? target.drain(maxDrain, action) : FluidStack.EMPTY;
    }
}
