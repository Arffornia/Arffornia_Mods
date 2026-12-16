package fr.thegostsniperfr.arffornia.machine;

import fr.thegostsniperfr.arffornia.multiblock.MachinePorts;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import fr.thegostsniperfr.arffornia.screen.ModMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The menu every machine shares: its slots laid out from the {@link SlotLayout}, the player inventory, the
 * {@link MachineData} numbers and, for a formed multiblock, its ports (sent when it opens) with their on/off states
 * (two data slots, {@link MachinePorts#pack}).
 */
public class MachineMenu extends AbstractContainerMenu {
    private final ResourceLocation machineId;
    private final SlotLayout layout;
    private final MachineScreenLayout screenLayout;
    private final boolean hasFuel;
    private final boolean hasTank;
    private final BlockPos pos;
    private final ContainerData data;
    @Nullable
    private final MachineBlockEntity machine;
    private final List<MachinePorts.Entry> ports;
    /** Server side: where the listed ports stand, in the client's order. */
    private final List<BlockPos> portPositions;
    private final int[] portStates = new int[MachinePorts.STATE_SLOTS];

    public MachineMenu(int containerId, Inventory inventory, MachineBlockEntity machine) {
        this(containerId, inventory, machine.getBlockPos(), machine.type().id(), machine.type().layout(), machine.items(), machine.fuelSlot(),
                machine.menuTank() != null, machine.data(), machine, MachinePorts.positions(machine));
    }

    public MachineMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, inventory, extraData.readBlockPos(), extraData.readResourceLocation(), SlotLayout.STREAM_CODEC.decode(extraData),
                extraData.readBoolean(), extraData.readBoolean(), MachinePorts.Entry.LIST_CODEC.decode(extraData));
    }

    private MachineMenu(int containerId, Inventory inventory, BlockPos pos, ResourceLocation machineId, SlotLayout layout, boolean hasFuel,
                        boolean hasTank, List<MachinePorts.Entry> ports) {
        this(containerId, inventory, pos, machineId, layout, new ItemStackHandler(layout.size()), hasFuel ? new ItemStackHandler(1) : null,
                hasTank, new SimpleContainerData(MachineData.COUNT), null, List.of(), ports);
    }

    private MachineMenu(int containerId, Inventory inventory, BlockPos pos, ResourceLocation machineId, SlotLayout layout,
                        IItemHandlerModifiable items, @Nullable IItemHandlerModifiable fuel, boolean hasTank, ContainerData data,
                        MachineBlockEntity machine, List<BlockPos> portPositions) {
        this(containerId, inventory, pos, machineId, layout, items, fuel, hasTank, data, machine, portPositions,
                MachinePorts.entries(machine, portPositions));
    }

    private MachineMenu(int containerId, Inventory inventory, BlockPos pos, ResourceLocation machineId, SlotLayout layout,
                        IItemHandlerModifiable items, @Nullable IItemHandlerModifiable fuel, boolean hasTank, ContainerData data,
                        @Nullable MachineBlockEntity machine, List<BlockPos> portPositions, List<MachinePorts.Entry> ports) {
        super(ModMenuTypes.MACHINE_MENU.get(), containerId);
        this.machineId = machineId;
        this.layout = layout;
        this.screenLayout = MachineScreenLayout.of(machineId, layout);
        this.hasFuel = fuel != null;
        this.hasTank = hasTank;
        this.pos = pos;
        this.data = data;
        this.machine = machine;
        this.portPositions = List.copyOf(portPositions);
        this.ports = List.copyOf(ports.subList(0, Math.min(ports.size(), MachinePorts.MAX)));
        for (int i = 0; i < layout.inputs(); i++) {
            MachineScreenLayout.Pos at = screenLayout.inputs().get(i);
            addSlot(new SlotItemHandler(items, i, at.x(), at.y()));
        }
        for (int i = 0; i < layout.outputs(); i++) {
            MachineScreenLayout.Pos at = screenLayout.outputs().get(i);
            addSlot(new SlotItemHandler(items, layout.outputSlot(i), at.x(), at.y()) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        if (fuel != null) {
            addSlot(new SlotItemHandler(fuel, 0, screenLayout.fuel().x(), screenLayout.fuel().y()) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return MachineBlockEntity.isFuel(stack);
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, MachineScreenLayout.INVENTORY_X + column * 18,
                        MachineScreenLayout.INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, MachineScreenLayout.INVENTORY_X + column * 18, MachineScreenLayout.INVENTORY_Y + 58));
        }
        addDataSlots(data);
        for (int slot = 0; slot < MachinePorts.STATE_SLOTS; slot++) {
            int index = slot;
            addDataSlot(new DataSlot() {
                @Override
                public int get() {
                    // the slots are read in order on each broadcast: the first reads the ports once for all of them
                    if (index == 0 && MachineMenu.this.machine != null) {
                        List<MachinePorts.State> states = MachineMenu.this.portPositions.stream()
                                .map(at -> MachinePorts.state(MachineMenu.this.machine, at)).toList();
                        for (int i = 0; i < portStates.length; i++) {
                            portStates[i] = MachinePorts.pack(states, i);
                        }
                    }
                    return portStates[index];
                }

                @Override
                public void set(int value) {
                    portStates[index] = value & 0xFFFF;
                }
            });
        }
    }

    public static void writeOpenData(RegistryFriendlyByteBuf buf, BlockPos pos, ResourceLocation machineId, SlotLayout layout,
                                     boolean hasFuel, boolean hasTank, List<MachinePorts.Entry> ports) {
        buf.writeBlockPos(pos);
        buf.writeResourceLocation(machineId);
        SlotLayout.STREAM_CODEC.encode(buf, layout);
        buf.writeBoolean(hasFuel);
        buf.writeBoolean(hasTank);
        MachinePorts.Entry.LIST_CODEC.encode(buf, ports.subList(0, Math.min(ports.size(), MachinePorts.MAX)));
    }

    /** The machine's ports, as listed in its Ports panel. */
    public List<MachinePorts.Entry> ports() {
        return ports;
    }

    public MachinePorts.State portState(int index) {
        return MachinePorts.unpack(portStates, index);
    }

    /** Server side: the machine this menu shows; null on the client. */
    @Nullable
    public MachineBlockEntity machine() {
        return machine;
    }

    /**
     * Server side: switches port {@code index} on or off on every face it shows outside the structure. The caller has
     * checked the player ({@code ServerPayloadChecks}); this checks the index and that the port still belongs to the
     * machine. Returns whether a port changed.
     */
    public boolean setPortEnabled(int index, boolean enabled) {
        if (machine == null || index < 0 || index >= portPositions.size()) {
            return false;
        }
        return MachinePorts.setEnabled(machine, portPositions.get(index), enabled);
    }

    /** The {@code machine} id of the recipes it runs, which picks the diagram its screen draws. */
    public ResourceLocation machineId() {
        return machineId;
    }

    public MachineScreenLayout screenLayout() {
        return screenLayout;
    }

    public SlotLayout layout() {
        return layout;
    }

    /** Whether the machine burns fuel: a firebox structure shows its fuel slot. */
    public boolean hasFuel() {
        return hasFuel;
    }

    /** Whether the screen shows a tank (the Assembler's wood tar, the Smelter's output). */
    public boolean hasTank() {
        return hasTank;
    }

    public BlockPos pos() {
        return pos;
    }

    public ContainerData data() {
        return data;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack source = slot.getItem();
        ItemStack moved = source.copy();
        int machineSlots = layout.size() + (hasFuel ? 1 : 0);
        boolean fromMachine = index < machineSlots;
        if (fromMachine) {
            if (!moveItemStackTo(source, machineSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean fuel = hasFuel && MachineBlockEntity.isFuel(source);
            boolean placed;
            if (fuel && !isRecipeInput(player, source)) {
                placed = moveItemStackTo(source, layout.size(), machineSlots, false) || moveItemStackTo(source, 0, layout.inputs(), false);
            } else {
                placed = moveItemStackTo(source, 0, layout.inputs(), false)
                        || fuel && moveItemStackTo(source, layout.size(), machineSlots, false);
            }
            if (!placed) {
                return ItemStack.EMPTY;
            }
        }
        if (source.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (source.getCount() == moved.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, source);
        return moved;
    }

    /** Logs, planks and charcoal burn but are also recipe inputs: shift-click sends those to the inputs first. */
    private boolean isRecipeInput(Player player, ItemStack stack) {
        if (!(player.level().getBlockEntity(pos) instanceof MachineBlockEntity machineAtPos)) {
            return false;
        }
        ResourceLocation machineId = machineAtPos.type().id();
        return player.level().getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .map(RecipeHolder::value)
                .filter(recipe -> recipe.machine().equals(machineId))
                .anyMatch(recipe -> recipe.ingredients().stream().anyMatch(ingredient -> ingredient.ingredient().test(stack)));
    }

    @Override
    public boolean stillValid(Player player) {
        return machine == null || machine.stillValid(player);
    }
}
