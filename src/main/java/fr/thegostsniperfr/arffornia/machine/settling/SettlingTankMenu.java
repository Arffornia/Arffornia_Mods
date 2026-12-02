package fr.thegostsniperfr.arffornia.machine.settling;

import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.screen.ModMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

/** The Settling Tank screen's menu: the slag slot, the player inventory and the tank numbers. */
public class SettlingTankMenu extends AbstractContainerMenu {
    public static final int AMOUNT_LOW = 0;
    public static final int AMOUNT_HIGH = 1;
    public static final int CAPACITY_LOW = 2;
    public static final int CAPACITY_HIGH = 3;
    public static final int FLUID = 4;
    public static final int PROGRESS = 5;
    public static final int STATUS = 6;
    public static final int WIDTH = 7;
    public static final int HEIGHT = 8;
    public static final int DEPTH = 9;
    public static final int DATA_COUNT = 10;
    public static final int SLAG_X = 152;
    public static final int SLAG_Y = 53;
    private static final int SLOT_SIZE = 18;
    private static final int PLAYER_INVENTORY_Y = 84;

    private final BlockPos pos;
    private final ContainerData data;
    @Nullable
    private final SettlingTankBlockEntity tank;

    SettlingTankMenu(int containerId, Inventory inventory, SettlingTankBlockEntity tank, ContainerData data) {
        this(containerId, inventory, tank.getBlockPos(), tank.items(), data, tank);
    }

    public SettlingTankMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, inventory, extraData.readBlockPos(), new ItemStackHandler(1), new SimpleContainerData(DATA_COUNT), null);
    }

    private SettlingTankMenu(int containerId, Inventory inventory, BlockPos pos, IItemHandlerModifiable items, ContainerData data,
                             @Nullable SettlingTankBlockEntity tank) {
        super(ModMenuTypes.SETTLING_TANK_MENU.get(), containerId);
        this.pos = pos;
        this.data = data;
        this.tank = tank;
        addSlot(new SlotItemHandler(items, SettlingTankBlockEntity.SLAG_SLOT, SLAG_X, SLAG_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * SLOT_SIZE, PLAYER_INVENTORY_Y + row * SLOT_SIZE));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * SLOT_SIZE, PLAYER_INVENTORY_Y + 58));
        }
        addDataSlots(data);
    }

    public BlockPos pos() {
        return pos;
    }

    public int amount() {
        return MachineData.join(data.get(AMOUNT_LOW), data.get(AMOUNT_HIGH));
    }

    public int capacity() {
        return MachineData.join(data.get(CAPACITY_LOW), data.get(CAPACITY_HIGH));
    }

    public Fluid fluid() {
        return BuiltInRegistries.FLUID.byId(data.get(FLUID));
    }

    public int progress() {
        return data.get(PROGRESS);
    }

    public MachineStatus status() {
        return MachineStatus.byOrdinal(data.get(STATUS));
    }

    public int width() {
        return data.get(WIDTH);
    }

    public int height() {
        return data.get(HEIGHT);
    }

    public int depth() {
        return data.get(DEPTH);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (index != 0 || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack source = slot.getItem();
        ItemStack moved = source.copy();
        if (!moveItemStackTo(source, 1, slots.size(), true)) {
            return ItemStack.EMPTY;
        }
        if (source.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, source);
        return moved;
    }

    @Override
    public boolean stillValid(Player player) {
        return tank == null || tank.stillValid(player);
    }
}
