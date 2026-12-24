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
 * asked count, and give nothing back, so an automated base backs up instead of filling the site for nothing. What the
 * open stage's module still misses goes on to {@link NoyauPort}, after the goal's share.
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

    /** One slot that takes what is asked: a pipe that tries every slot of the storage would ask seventy times. */
    @Override
    public int getSlots() {
        return 1;
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        int offered = stack.isEmpty() ? 0 : Math.min(stack.getCount(), missing(stack.getItem()));
        int taken = offered == 0 ? 0 : offered - ItemHandlerHelper.insertItemStacked(elevator.itemHandler, stack.copyWithCount(offered), simulate).getCount();
        return elevator.noyauHandler().insertItem(0, taken == 0 ? stack : stack.copyWithCount(stack.getCount() - taken), simulate);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return Item.ABSOLUTE_MAX_STACK_SIZE;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return missing(stack.getItem()) > 0 || elevator.noyauHandler().isItemValid(0, stack);
    }
}
