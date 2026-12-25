package fr.thegostsniperfr.arffornia.machine;

import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.MergedProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionLinked;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A machine that runs {@code arffornia:machine} recipes for the progression it belongs to (#18): slots from its
 * {@link SlotLayout}, a clamped FE buffer, a {@link RecipeProcessor} and the numbers its {@link MachineMenu} shows.
 * A single-block machine also has a {@link SideConfig} for the faces automation reaches; a multiblock master has none,
 * its ports carry their own.
 */
public abstract class MachineBlockEntity extends BlockEntity implements ProgressionLinked, MenuProvider {
    private static final double MAX_MENU_DISTANCE_SQR = 64.0;

    private final MachineType type;
    private final ItemStackHandler items;
    private final MachineEnergyStorage energy;
    private final RecipeProcessor processor;
    @Nullable
    private final SideConfig sides;
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case MachineData.PROGRESS -> menuProgress();
                case MachineData.ENERGY_LOW -> MachineData.low(energy.getEnergyStored());
                case MachineData.ENERGY_HIGH -> MachineData.high(energy.getEnergyStored());
                case MachineData.CAPACITY_LOW -> MachineData.low(energy.getMaxEnergyStored());
                case MachineData.CAPACITY_HIGH -> MachineData.high(energy.getMaxEnergyStored());
                case MachineData.STATUS -> status().ordinal();
                case MachineData.BURN -> menuBurn();
                case MachineData.FLUID_AMOUNT -> menuTank() != null ? menuTank().getFluidInTank(0).getAmount() : 0;
                case MachineData.FLUID_CAPACITY -> menuTank() != null ? menuTank().getTankCapacity(0) : 0;
                case MachineData.FLUID_ID -> menuTank() != null ? BuiltInRegistries.FLUID.getId(menuTank().getFluidInTank(0).getFluid()) : 0;
                case MachineData.REDSTONE -> redstone.ordinal();
                case MachineData.MISSING_FLUID -> BuiltInRegistries.FLUID.getId(processor.missingFluid());
                case MachineData.RECIPE -> menuRecipe();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return MachineData.COUNT;
        }
    };
    private long linkedProgressionId = ModAttachments.NO_PROGRESSION;
    /** Spec 023 {@code machine_unpowered}: fired once when a machine has waited this long for power. */
    public static final int UNPOWERED_TICKS = 20 * 20;
    private int unpoweredTicks;
    /**
     * Its items were put there by a tutorial step back replaying earlier steps (spec 023): what it makes of them is not
     * the player's doing, so it fires no trigger until something other than its own crafting changes its inputs
     * (taking out what the replay made is not an answer).
     */
    private boolean replayed;
    private boolean processing;
    private RedstoneMode redstone = RedstoneMode.IGNORED;

    protected MachineBlockEntity(BlockEntityType<?> blockEntityType, MachineType type, BlockPos pos, BlockState state) {
        this(blockEntityType, type, pos, state, null);
    }

    protected MachineBlockEntity(BlockEntityType<?> blockEntityType, MachineType type, BlockPos pos, BlockState state,
                                 @Nullable SideConfig sides) {
        super(blockEntityType, pos, state);
        this.type = type;
        this.sides = sides;
        this.processor = new RecipeProcessor(type, this::maxBatch);
        this.energy = new MachineEnergyStorage(type.energyCapacity(), type.maxReceive(), this::setChanged);
        this.items = new ItemStackHandler(type.layout().size()) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return !type.layout().isInput(slot) || lockedRecipe().map(recipe -> recipe.hasRoomFor(stack, slot, stacks.subList(0, type.layout().inputs()))).orElse(true);
            }

            @Override
            protected void onContentsChanged(int slot) {
                processor.onInventoryChanged();
                onItemsChanged();
                if (replayed && !processing && slot < type.layout().inputs()) {
                    replayed = false;
                    unpoweredTicks = 0;
                    processor.forgetLock();
                }
                setChanged();
            }
        };
    }

    protected void onItemsChanged() {
    }

    public void serverTick(ServerLevel level) {
        boolean changed;
        processing = true;
        try {
            if (redstone != RedstoneMode.IGNORED && canOperate() && !redstone.allows(powered(level))) {
                processor.hold(MachineStatus.REDSTONE);
                changed = false;
            } else {
                changed = canOperate() ? processor.tick(level, items, this::drawPower, fluidInput(), fluidOutput(), linkedProgressionId, !replayed) : processor.halt(MachineStatus.NOT_FORMED);
            }
        } finally {
            processing = false;
        }
        if (changed) {
            setChanged();
        }
        unpoweredTicks = processor.status() == MachineStatus.NO_ENERGY ? unpoweredTicks + 1 : 0;
        if (unpoweredTicks == UNPOWERED_TICKS && !replayed) {
            TriggerBus.fireForProgression(level.getServer(), linkedProgressionId, TriggerEvent.of("machine_unpowered",
                    Map.of("machine", type.id().toString(), "seconds", UNPOWERED_TICKS / 20)).at(worldPosition));
        }
    }

    /** Whether a redstone signal reaches this machine. */
    protected boolean powered(ServerLevel level) {
        return level.hasNeighborSignal(worldPosition);
    }

    /** Powers one tick of a craft of {@code batch} crafts; FE from the buffer unless a machine has other sources. */
    protected boolean drawPower(int fePerTick, int batch) {
        return energy.consume(fePerTick);
    }

    /** Where recipe fluid ingredients are drained from; null when this machine has no fluid input. */
    @Nullable
    protected IFluidHandler fluidInput() {
        return null;
    }

    /** Where recipe fluid results go; null when this machine has no fluid output. */
    @Nullable
    protected IFluidHandler fluidOutput() {
        return null;
    }

    /** The tank the screen shows: the fluid input, else the fluid output; null shows none. */
    @Nullable
    public IFluidHandler menuTank() {
        IFluidHandler input = fluidInput();
        IFluidHandler tank = input != null ? input : fluidOutput();
        return tank != null && tank.getTanks() > 0 && tank.getTankCapacity(0) > 0 ? tank : null;
    }

    /** The fuel slot the screen shows, or null when this machine burns no fuel. */
    @Nullable
    public IItemHandlerModifiable fuelSlot() {
        return null;
    }

    /** Fire left, in {@link MachineData#PROGRESS_SCALE} parts; 0 for a machine without fuel. */
    protected int menuBurn() {
        return 0;
    }

    // A fuel that leaves an item behind (a lava bucket) would jam the only slot: nothing can take the remainder out.
    public static boolean isFuel(ItemStack stack) {
        return stack.getBurnTime(RecipeType.SMELTING) > 0 && !stack.hasCraftingRemainingItem();
    }

    /** The progress arrow of the screen, in {@link MachineData#PROGRESS_SCALE} parts. */
    protected int menuProgress() {
        return MachineData.scaledProgress(processor.progress(), processor.maxProgress());
    }

    private Optional<MachineRecipe> lockedRecipe() {
        return level == null || processor.selected() == null ? Optional.empty()
                : MachineRecipe.allOf(level.getRecipeManager(), type.id()).stream().filter(holder -> holder.id().equals(processor.selected())).findFirst().map(RecipeHolder::value);
    }

    private int menuRecipe() {
        if (level == null || processor.selected() == null) {
            return 0;
        }
        List<ResourceLocation> ids = MachineRecipe.allOf(level.getRecipeManager(), type.id()).stream().map(RecipeHolder::id).toList();
        int place = ids.indexOf(processor.selected());
        return place < 0 ? MachineData.UNKNOWN_RECIPE : place + 1;
    }

    /** How many crafts of {@code recipe} this machine may run at once, in the recipe's time; 0 when it cannot run it. */
    protected int maxBatch(MachineRecipe recipe) {
        return 1;
    }

    /** False while the machine cannot work at all, for example a multiblock that is not formed. */
    protected boolean canOperate() {
        return true;
    }

    /** @return false when {@code player} may not use this machine; they were told why. */
    public boolean openMenu(ServerPlayer player) {
        if (!MachineProgressions.checkUse(player, linkedProgressionId)) {
            return false;
        }
        player.openMenu(this, this::writeMenuData);
        return true;
    }

    /** What the client menu needs to build itself; read back by the menu type's factory. */
    protected void writeMenuData(RegistryFriendlyByteBuf buf) {
        MachineMenu.writeOpenData(buf, type.id(), worldPosition, type.layout(), fuelSlot() != null, menuTank() != null);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(type.titleKey());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(containerId, inventory, this);
    }

    public boolean stillValid(Player player) {
        return level != null && player.level() == level && level.getBlockEntity(worldPosition) == this && canOperate()
                && player.distanceToSqr(worldPosition.getCenter()) <= MAX_MENU_DISTANCE_SQR
                && (!(player instanceof ServerPlayer serverPlayer) || MachineProgressions.isOwner(serverPlayer, linkedProgressionId));
    }

    @Nullable
    public IItemHandler itemView(SideMode mode) {
        return MachineItemView.of(items, type.layout(), mode);
    }

    @Nullable
    public IEnergyStorage energyView(SideMode mode) {
        return mode.allowsInsert() ? energy : null;
    }

    /** The item handler automation gets through {@code side}; a null side (no face, e.g. a probe) sees every slot. */
    @Nullable
    public IItemHandler itemCapability(@Nullable Direction side) {
        if (sides == null) {
            return null;
        }
        return itemView(side == null ? SideMode.BOTH : sides.get(side));
    }

    public boolean hasSides() {
        return sides != null;
    }

    /** Switches {@code face} to its next mode; empty when this machine has no configurable faces. */
    public Optional<SideMode> cycleSide(Direction face) {
        if (sides == null) {
            return Optional.empty();
        }
        SideMode mode = sides.cycle(face);
        setChanged();
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
        }
        return Optional.of(mode);
    }

    @Nullable
    public ResourceLocation selectedRecipeId() {
        return processor.selected();
    }

    /** Locks the machine on a recipe, or on none; the caller has checked the recipe belongs to this machine and is unlocked. */
    public void selectRecipe(@Nullable ResourceLocation recipeId) {
        if (processor.select(recipeId)) {
            setChanged();
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    public MachineType type() {
        return type;
    }

    /** A tutorial plot was rebuilt around this machine and the replay left items in it. */
    public void markReplayed() {
        replayed = true;
    }

    public boolean replayed() {
        return replayed;
    }

    public ItemStackHandler items() {
        return items;
    }

    public MachineEnergyStorage energy() {
        return energy;
    }

    public ContainerData data() {
        return data;
    }

    public MachineStatus status() {
        return processor.status();
    }

    public RedstoneMode redstone() {
        return redstone;
    }

    /** A redstone mode picked on the machine's screen. */
    public void setRedstone(RedstoneMode mode) {
        redstone = mode;
        setChanged();
    }

    @Nullable
    protected MachineRecipe recipe() {
        return processor.recipe();
    }

    public int progress() {
        return processor.progress();
    }

    public NonNullList<ItemStack> contents() {
        NonNullList<ItemStack> stacks = NonNullList.create();
        for (int slot = 0; slot < items.getSlots(); slot++) {
            stacks.add(items.getStackInSlot(slot));
        }
        return stacks;
    }

    public long linkedProgressionId() {
        return linkedProgressionId;
    }

    @Override
    public long linkedProgression() {
        return linkedProgressionId;
    }

    @Override
    public void linkToProgression(long progressionId) {
        this.linkedProgressionId = progressionId;
        setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            MergedProgressions.loaded(serverLevel, this);
            Progressions.ensureKnown(serverLevel.getServer(), linkedProgressionId);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("inventory", items.serializeNBT(registries));
        tag.putInt("inputs", type.layout().inputs());
        tag.putInt("energy", energy.getEnergyStored());
        tag.put("processor", processor.save());
        tag.putLong("linkedProgressionId", linkedProgressionId);
        tag.putInt("redstone", redstone.ordinal());
        if (sides != null) {
            tag.put("sides", sides.save());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ItemStackHandler saved = new ItemStackHandler();
        saved.deserializeNBT(registries, tag.getCompound("inventory"));
        SlotLayout layout = type.layout();
        // A layout may gain input slots (the Smelter went from 2 to 3, spec 028): outputs were saved after the old inputs.
        int savedInputs = tag.contains("inputs") ? tag.getInt("inputs") : Math.max(0, saved.getSlots() - layout.outputs());
        for (int slot = 0; slot < Math.min(savedInputs, layout.inputs()); slot++) {
            items.setStackInSlot(slot, saved.getStackInSlot(slot));
        }
        for (int output = 0; output < layout.outputs() && savedInputs + output < saved.getSlots(); output++) {
            items.setStackInSlot(layout.outputSlot(output), saved.getStackInSlot(savedInputs + output));
        }
        energy.setEnergy(tag.getInt("energy"));
        processor.load(tag.getCompound("processor"));
        linkedProgressionId = tag.contains("linkedProgressionId") ? tag.getLong("linkedProgressionId") : ModAttachments.NO_PROGRESSION;
        redstone = RedstoneMode.byOrdinal(tag.getInt("redstone"));
        if (sides != null) {
            sides.load(tag.getCompound("sides"));
        }
    }
}
