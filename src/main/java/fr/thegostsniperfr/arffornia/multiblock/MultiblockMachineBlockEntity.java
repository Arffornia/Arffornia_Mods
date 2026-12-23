package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineType;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.TankView;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * The machine of a formed structure, at the trigger's position. It owns inventory, energy and recipe processing; the
 * other blocks are {@link MultiblockPartBlock}s pointing here. It remembers the trigger block it replaced and where its
 * parts are, so any shape can be taken apart. Once formed it is drawn with the GeckoLib model named after its block
 * ({@code geo/block/<block>.geo.json}), playing {@code working} while a recipe runs and {@code idle} otherwise.
 * <p>
 * Spec 028: a structure built with one or more fireboxes keeps a fuel slot, filled through any firebox, and burns
 * vanilla furnace fuel at the vanilla rate while a craft runs (one tick of burn time per craft tick and per craft of the
 * batch) whenever its FE buffer cannot pay. A lit fuel item burns down even when nothing is crafted, as in a furnace. A machine that declares a {@link #fluidOutputCapacity()} and is built with a
 * fluid output port gets a tank for recipe fluid results, drained through that port. A kinetic input port
 * ({@link KineticDrive}) stays a Create block in the formed structure and powers crafts for free while it turns fast enough.
 */
public class MultiblockMachineBlockEntity extends MachineBlockEntity implements GeoBlockEntity {
    private static final int IDLE_AFTER_TICKS = 20;

    private BlockState original = Blocks.AIR.defaultBlockState();
    private List<BlockPos> parts = List.of();
    private boolean mirrored;
    private int units = 1;
    private boolean disassembling;
    private boolean working;
    private int ticksSinceRunning = IDLE_AFTER_TICKS;
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private int fireboxes;
    private List<BlockPos> kineticDrives = List.of();
    private int burnLeft;
    /** Burn time of the fuel item last put on the fire, for the screen's flame. */
    private int burnTotal;
    /** Whether the fire already paid for a craft this tick. */
    private boolean firePaid;
    private final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return fireboxes > 0 && isFuel(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final IItemHandler fuelInput = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return fuel.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return fuel.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return fuel.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return fuel.isItemValid(slot, stack);
        }
    };
    private boolean hasFluidOutput;
    private final FluidTank fluidTank = new FluidTank(0) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final IFluidHandler fluidTankOutput = new TankView(fluidTank, false);

    public MultiblockMachineBlockEntity(BlockEntityType<?> blockEntityType, MachineType type, BlockPos pos, BlockState state) {
        super(blockEntityType, type, pos, state);
    }

    void formed(BlockState trigger, Formation formation, long progressionId) {
        this.original = trigger;
        this.parts = formation.positions().stream().filter(pos -> !pos.equals(worldPosition)).toList();
        this.mirrored = formation.mirrored();
        this.units = formation.units();
        this.fireboxes = countPorts(PortKind.FIREBOX);
        this.kineticDrives = parts.stream().filter(pos -> level != null && level.getBlockEntity(pos) instanceof KineticDrive).toList();
        this.hasFluidOutput = fluidOutputCapacity() > 0 && countPorts(PortKind.FLUID_OUTPUT) > 0;
        fluidTank.setCapacity(hasFluidOutput ? fluidOutputCapacity() : 0);
        linkToProgression(progressionId);
        onFormed();
    }

    private int countPorts(PortKind kind) {
        int count = 0;
        for (BlockPos pos : parts) {
            if (level != null && level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.port().orElse(null) == kind) {
                count++;
            }
        }
        return count;
    }

    /** The tank of recipe fluid results once built with a fluid output port, in mB; 0 for a machine that makes no fluid. */
    protected int fluidOutputCapacity() {
        return 0;
    }

    @Nullable
    @Override
    public IItemHandlerModifiable fuelSlot() {
        return fireboxes > 0 ? fuel : null;
    }

    @Override
    protected int menuBurn() {
        return burnTotal > 0 ? MachineData.scaledProgress(burnLeft, burnTotal) : 0;
    }

    /** How many fireboxes power this structure. */
    public int fireboxes() {
        return fireboxes;
    }

    /** The fuel waiting in the fireboxes; a slot that takes only furnace fuel, and nothing while there is no firebox. */
    public IItemHandler fuel() {
        return fuel;
    }

    /** Fuel ticks left in the fire. */
    public int burnLeft() {
        return burnLeft;
    }

    /** The recipe fluid tank, empty with no capacity when the structure has no fluid output port. */
    public FluidTank fluidTank() {
        return fluidTank;
    }

    /** What a port of {@code kind} reaches on this machine for {@code mode}: a firebox the fuel, any other port the slots. */
    @Nullable
    public IItemHandler portItems(PortKind kind, SideMode mode) {
        if (kind == PortKind.FIREBOX) {
            return fireboxes > 0 && mode.allowsInsert() ? fuelInput : null;
        }
        return itemView(mode);
    }

    /** Where the structure's kinetic input ports stand. */
    public List<BlockPos> kineticDrives() {
        return kineticDrives;
    }

    /**
     * Any block of the structure takes the signal: once formed, a player cannot tell where the controller was.
     * Two blocks around must be loaded: a solid neighbour passes on the signal of its own neighbours.
     */
    @Override
    protected boolean powered(ServerLevel level) {
        return super.powered(level) || parts.stream().anyMatch(pos -> level.isAreaLoaded(pos, 2) && level.hasNeighborSignal(pos));
    }

    /** Rotation first, since it costs nothing once a wheel turns, then FE, then fuel. */
    @Override
    protected boolean drawPower(int fePerTick, int batch) {
        if (turning() || super.drawPower(fePerTick, batch)) {
            return true;
        }
        if (fireboxes == 0) {
            return false;
        }
        if (burnLeft <= 0) {
            ItemStack stack = fuel.getStackInSlot(0);
            int burnTime = stack.getBurnTime(RecipeType.SMELTING);
            if (burnTime <= 0) {
                return false;
            }
            fuel.extractItem(0, 1, false);
            burnLeft += burnTime;
            burnTotal = burnLeft;
        }
        burnLeft = Math.max(0, burnLeft - batch);
        firePaid = true;
        setChanged();
        return true;
    }

    private boolean turning() {
        if (level == null) {
            return false;
        }
        for (BlockPos pos : kineticDrives) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof KineticDrive drive && drive.turnsFastEnough()) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    @Override
    protected IFluidHandler fluidOutput() {
        return hasFluidOutput ? fluidTank : null;
    }

    @Override
    public NonNullList<ItemStack> contents() {
        NonNullList<ItemStack> stacks = super.contents();
        stacks.add(fuel.getStackInSlot(0));
        return stacks;
    }

    /** Called once the structure is formed and its parts are known. */
    protected void onFormed() {
    }

    /** What a fluid port of this machine exposes for {@code mode}; null when the machine has no tank. */
    @Nullable
    public IFluidHandler fluidView(SideMode mode) {
        return hasFluidOutput && mode == SideMode.OUTPUT ? fluidTankOutput : null;
    }

    /**
     * Puts every block of the structure back as it was before formation, except {@code removed}, the block being
     * broken. Called once, by whichever block of the structure goes first.
     */
    void disassemble(BlockPos removed) {
        if (disassembling || level == null || level.isClientSide()) {
            return;
        }
        disassembling = true;
        for (BlockPos pos : parts) {
            if (pos.equals(removed)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.belongsTo(worldPosition)) {
                level.setBlock(pos, part.original(), 3);
            } else if (level.getBlockEntity(pos) instanceof FormsInPlace inPlace) {
                inPlace.leaveStructure();
            }
        }
        if (!worldPosition.equals(removed)) {
            level.setBlock(worldPosition, original, 3);
        }
    }

    @Override
    public void serverTick(ServerLevel level) {
        firePaid = false;
        super.serverTick(level);
        if (burnLeft > 0 && !firePaid) {
            burnLeft--;
            setChanged();
        }
        ticksSinceRunning = status() == MachineStatus.RUNNING ? 0 : Math.min(ticksSinceRunning + 1, IDLE_AFTER_TICKS);
        // An underpowered machine alternates RUNNING and NO_ENERGY every few ticks; it should look like it keeps working.
        boolean looksWorking = ticksSinceRunning < IDLE_AFTER_TICKS;
        if (looksWorking != working) {
            working = looksWorking;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Whether a recipe is running; on the client, as last sent by the server. */
    public boolean working() {
        return working;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        String model = BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).getPath();
        RawAnimation workingLoop = RawAnimation.begin().thenLoop("animation." + model + ".working");
        RawAnimation idleLoop = RawAnimation.begin().thenLoop("animation." + model + ".idle");
        controllers.add(new AnimationController<>(this, "state", 5, state -> state.setAndContinue(working ? workingLoop : idleLoop)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }

    @Override
    protected boolean canOperate() {
        return !parts.isEmpty();
    }

    public BlockState original() {
        return original;
    }

    public List<BlockPos> parts() {
        return parts;
    }

    public boolean mirrored() {
        return mirrored;
    }

    /** How many units the structure links, such as the kilns of an Alloy Furnace; 1 for a single structure. */
    public int units() {
        return units;
    }

    VoxelShape supportShape(BlockPos pos) {
        int floor = Math.min(worldPosition.getY(), parts.stream().mapToInt(BlockPos::getY).min().orElse(worldPosition.getY()));
        return getBlockState().getBlock() instanceof MultiblockMasterBlock master && !parts.isEmpty() ? master.supportShape(pos.getY() - floor) : Shapes.block();
    }

    public AABB bounds() {
        AABB box = new AABB(worldPosition);
        for (BlockPos pos : parts) {
            box = box.minmax(new AABB(pos));
        }
        return box;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("original", NbtUtils.writeBlockState(original));
        ListTag list = new ListTag();
        parts.forEach(pos -> list.add(NbtUtils.writeBlockPos(pos)));
        tag.put("parts", list);
        tag.putBoolean("mirrored", mirrored);
        tag.putInt("units", units);
        tag.putInt("fireboxes", fireboxes);
        tag.putInt("burnLeft", burnLeft);
        tag.putInt("burnTotal", burnTotal);
        ListTag drives = new ListTag();
        kineticDrives.forEach(pos -> drives.add(NbtUtils.writeBlockPos(pos)));
        tag.put("kineticDrives", drives);
        tag.put("fuel", fuel.serializeNBT(registries));
        tag.putBoolean("hasFluidOutput", hasFluidOutput);
        tag.put("fluidTank", fluidTank.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        original = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("original"));
        List<BlockPos> loaded = new ArrayList<>();
        for (Tag entry : tag.getList("parts", Tag.TAG_INT_ARRAY)) {
            NbtUtils.readBlockPos(wrap(entry), "pos").ifPresent(loaded::add);
        }
        parts = List.copyOf(loaded);
        List<BlockPos> drives = new ArrayList<>();
        for (Tag entry : tag.getList("kineticDrives", Tag.TAG_INT_ARRAY)) {
            NbtUtils.readBlockPos(wrap(entry), "pos").ifPresent(drives::add);
        }
        kineticDrives = List.copyOf(drives);
        mirrored = tag.getBoolean("mirrored");
        units = Math.max(1, tag.getInt("units"));
        working = tag.getBoolean("working");
        fireboxes = Math.max(0, tag.getInt("fireboxes"));
        burnLeft = Math.max(0, tag.getInt("burnLeft"));
        burnTotal = Math.max(burnLeft, tag.getInt("burnTotal"));
        if (tag.contains("fuel")) {
            fuel.deserializeNBT(registries, tag.getCompound("fuel"));
        }
        hasFluidOutput = tag.getBoolean("hasFluidOutput") && fluidOutputCapacity() > 0;
        fluidTank.setCapacity(hasFluidOutput ? fluidOutputCapacity() : 0);
        fluidTank.readFromNBT(registries, tag.getCompound("fluidTank"));
    }

    private static CompoundTag wrap(Tag entry) {
        CompoundTag holder = new CompoundTag();
        holder.put("pos", entry);
        return holder;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("original", NbtUtils.writeBlockState(original));
        ListTag list = new ListTag();
        parts.forEach(pos -> list.add(NbtUtils.writeBlockPos(pos)));
        tag.put("parts", list);
        tag.putBoolean("mirrored", mirrored);
        tag.putInt("units", units);
        tag.putBoolean("working", working);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
