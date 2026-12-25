package fr.thegostsniperfr.arffornia.machine;

import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import fr.thegostsniperfr.arffornia.screen.ModMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The menu every machine shares: its slots laid out from the {@link SlotLayout}, the player inventory and the
 * {@link MachineData} numbers.
 */
public class MachineMenu extends AbstractContainerMenu {
    public static final int INPUT_X = 44;
    public static final int OUTPUT_X = 116;
    public static final int SLOTS_Y = 17;
    public static final int COLUMNS = 3;
    /** Under the progress bar, between inputs and outputs, with the flame above it as in a furnace. */
    public static final int FUEL_X = 98;
    public static final int FUEL_Y = 47;
    private static final int SLOT_SIZE = 18;
    private static final int PLAYER_INVENTORY_Y = 84;

    /** Menu buttons from this id on pick a redstone mode by its ordinal. */
    public static final int SET_REDSTONE = 1;
    /** Menu buttons from this id on lock the machine on a recipe, this very id on none. */
    public static final int SET_RECIPE = 100;

    private final ResourceLocation machineId;
    private final SlotLayout layout;
    private final boolean hasFuel;
    private final boolean hasTank;
    private final BlockPos pos;
    private final ContainerData data;
    @Nullable
    private final MachineBlockEntity machine;

    public MachineMenu(int containerId, Inventory inventory, MachineBlockEntity machine) {
        this(containerId, inventory, machine.type().id(), machine.getBlockPos(), machine.type().layout(), machine.items(), machine.fuelSlot(),
                machine.menuTank() != null, machine.data(), machine);
    }

    public MachineMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, inventory, extraData.readResourceLocation(), extraData.readBlockPos(), SlotLayout.STREAM_CODEC.decode(extraData),
                extraData.readBoolean(), extraData.readBoolean());
    }

    private MachineMenu(int containerId, Inventory inventory, ResourceLocation machineId, BlockPos pos, SlotLayout layout, boolean hasFuel, boolean hasTank) {
        this(containerId, inventory, machineId, pos, layout, new ItemStackHandler(layout.size()), hasFuel ? new ItemStackHandler(1) : null,
                hasTank, new SimpleContainerData(MachineData.COUNT), null);
    }

    private MachineMenu(int containerId, Inventory inventory, ResourceLocation machineId, BlockPos pos, SlotLayout layout, IItemHandlerModifiable items,
                        @Nullable IItemHandlerModifiable fuel, boolean hasTank, ContainerData data, @Nullable MachineBlockEntity machine) {
        super(ModMenuTypes.MACHINE_MENU.get(), containerId);
        this.machineId = machineId;
        this.layout = layout;
        this.hasFuel = fuel != null;
        this.hasTank = hasTank;
        this.pos = pos;
        this.data = data;
        this.machine = machine;
        // Four inputs read as one group in a square rather than a row of three and one left over.
        int columns = layout.inputs() == 4 ? 2 : COLUMNS;
        int inputX = INPUT_X + (COLUMNS - columns) * SLOT_SIZE / 2;
        for (int i = 0; i < layout.inputs(); i++) {
            addSlot(new SlotItemHandler(items, i, inputX + (i % columns) * SLOT_SIZE, SLOTS_Y + (i / columns) * SLOT_SIZE));
        }
        for (int i = 0; i < layout.outputs(); i++) {
            addSlot(new SlotItemHandler(items, layout.outputSlot(i), OUTPUT_X + (i % 2) * SLOT_SIZE, SLOTS_Y + (i / 2) * SLOT_SIZE) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        if (fuel != null) {
            addSlot(new SlotItemHandler(fuel, 0, FUEL_X, FUEL_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return MachineBlockEntity.isFuel(stack);
                }
            });
        }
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

    public static void writeOpenData(RegistryFriendlyByteBuf buf, ResourceLocation machineId, BlockPos pos, SlotLayout layout, boolean hasFuel,
                                     boolean hasTank) {
        buf.writeResourceLocation(machineId);
        buf.writeBlockPos(pos);
        SlotLayout.STREAM_CODEC.encode(buf, layout);
        buf.writeBoolean(hasFuel);
        buf.writeBoolean(hasTank);
    }

    /** The {@link MachineType} id, so the client can pick the screen drawn for that machine. */
    public ResourceLocation machineId() {
        return machineId;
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

    /** Whether a player may lock this machine on one recipe. */
    public boolean canLockRecipe() {
        return MachineTypes.ASSEMBLER.id().equals(machineId);
    }

    /** The recipe the machine is locked on, as this side knows the recipes; empty without a lock or when that recipe is gone. */
    public Optional<RecipeHolder<MachineRecipe>> lockedRecipe(RecipeManager manager) {
        int choice = data.get(MachineData.RECIPE);
        List<RecipeHolder<MachineRecipe>> recipes = choice > 0 ? MachineRecipe.allOf(manager, machineId) : List.of();
        return choice > 0 && choice <= recipes.size() ? Optional.of(recipes.get(choice - 1)) : Optional.empty();
    }

    /** {@value #SET_REDSTONE} plus a {@link RedstoneMode} ordinal, or {@value #SET_RECIPE} plus a {@link MachineData#RECIPE}. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (machine == null || !(player instanceof ServerPlayer serverPlayer)
                || !ServerPayloadChecks.isInteractingWith(serverPlayer, this, machine, machine.getBlockPos())) {
            return false;
        }
        return id >= SET_RECIPE ? lockRecipe(serverPlayer.server, id - SET_RECIPE) : setRedstone(id - SET_REDSTONE);
    }

    /** Only the Smelter's screen has the control, so no other machine takes a mode: its screen could not set it back. */
    private boolean setRedstone(int mode) {
        if (!MachineTypes.SMELTER.id().equals(machineId) || mode < 0 || mode >= RedstoneMode.values().length) {
            return false;
        }
        machine.setRedstone(RedstoneMode.values()[mode]);
        return true;
    }

    private boolean lockRecipe(MinecraftServer server, int choice) {
        List<RecipeHolder<MachineRecipe>> recipes = MachineRecipe.allOf(server.getRecipeManager(), machineId);
        if (!canLockRecipe() || choice > recipes.size()) {
            return false;
        }
        if (choice == 0) {
            machine.selectRecipe(null);
            return true;
        }
        RecipeHolder<MachineRecipe> recipe = recipes.get(choice - 1);
        if (!Stages.isUnlocked(server, machine.linkedProgressionId(), recipe.value().stage())) {
            return false;
        }
        machine.selectRecipe(recipe.id());
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return machine == null || machine.stillValid(player);
    }
}
