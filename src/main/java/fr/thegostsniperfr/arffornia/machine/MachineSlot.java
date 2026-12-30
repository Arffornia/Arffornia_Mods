package fr.thegostsniperfr.arffornia.machine;

import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * A slot of a machine's screen that tells the machine about every change. {@link SlotItemHandler#setChanged} does
 * nothing, and it is all a shift-click calls when it merges stacks.
 */
public class MachineSlot extends SlotItemHandler {
    private final IItemHandlerModifiable items;

    public MachineSlot(IItemHandlerModifiable items, int index, int x, int y) {
        super(items, index, x, y);
        this.items = items;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        items.setStackInSlot(getSlotIndex(), getItem());
    }
}
