package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.NotNull;

/**
 * The quay ports as hoppers, funnels, pipes and export buses see them: they take what {@link Want} lists, up to the
 * asked count, and give nothing back, so an automated base backs up instead of filling the site for nothing.
 */
public record QuayIntake(SpaceElevatorBlockEntity elevator) implements IItemHandler {
    private int missing(Item item) {
        return Want.missing(elevator.wants(), item);
    }

    /** What fits of {@code stack}, without changing it; returns how many were taken. */
    public int deliver(ItemStack stack) {
        int offered = stack.isEmpty() ? 0 : Math.min(stack.getCount(), missing(stack.getItem()));
        return offered == 0 ? 0 : offered - ItemHandlerHelper.insertItemStacked(elevator.itemHandler, stack.copyWithCount(offered), false).getCount();
    }

    /** Delivers everything wanted from the player's inventory; returns how many items. */
    public int deliverAll(Player player) {
        int taken = 0;
        for (ItemStack stack : player.getInventory().items) {
            int some = deliver(stack);
            stack.shrink(some);
            taken += some;
        }
        return taken;
    }

    @Override
    public int getSlots() {
        return elevator.itemHandler.getSlots();
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return elevator.itemHandler.getStackInSlot(slot);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        int offered = stack.isEmpty() ? 0 : Math.min(stack.getCount(), missing(stack.getItem()));
        if (offered == 0) {
            return stack;
        }
        int taken = offered - elevator.itemHandler.insertItem(slot, stack.copyWithCount(offered), simulate).getCount();
        return taken == 0 ? stack : stack.copyWithCount(stack.getCount() - taken);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return elevator.itemHandler.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return missing(stack.getItem()) > 0;
    }
}
