package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineType;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.TankView;
import fr.thegostsniperfr.arffornia.machine.alloy.MoltenChannelBlock;
import fr.thegostsniperfr.arffornia.machine.smelter.SmelterControllerBlock;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The machine of a formed structure, at the trigger's position. It owns inventory, energy and recipe processing; the
 * other blocks are {@link MultiblockPartBlock}s pointing here. It remembers the trigger block it replaced and where its
 * parts are, so any shape can be taken apart. Once formed it is drawn with the GeckoLib model named after its block
 * ({@code geo/block/<block>.geo.json}), playing the clips its state calls for ({@link MachineClips}).
 * <p>
 * Spec 028: a structure built with one or more fireboxes keeps a fuel slot, filled through any firebox, and burns
 * vanilla furnace fuel at the vanilla rate while a craft runs (one tick of burn time per craft tick and per craft of the
 * batch) whenever its FE buffer cannot pay. A lit fuel item burns down even when nothing is crafted, as in a furnace. A machine that declares a {@link #fluidOutputCapacity()} and is built with a
 * fluid output port gets a tank for recipe fluid results, drained through that port. A kinetic input port
 * ({@link KineticDrive}) stays a Create block in the formed structure and powers crafts for free while it turns fast enough.
 */
public class MultiblockMachineBlockEntity extends MachineBlockEntity implements GeoBlockEntity {
    private static final int IDLE_AFTER_TICKS = 20;
    private static final int CRAFT_OVER_AFTER_TICKS = 3;
    private static final String LAYOUT_TAG = "layout";
    private static final String PACKED_PARTS_TAG = "packedParts";
    private static final int NOTICE_RANGE = 32;

    private BlockState original = Blocks.AIR.defaultBlockState();
    private List<BlockPos> parts = List.of();
    /** The same as {@link #parts}: every item, fluid or energy call on a port asks whether the port is still one of them. */
    private Set<BlockPos> partSet = Set.of();
    @Nullable
    private AABB bounds;
    private boolean mirrored;
    private int units = 1;
    private boolean disassembling;
    private boolean working;
    private int ticksSinceRunning = IDLE_AFTER_TICKS;
    private boolean burning;
    private int ticksSinceBurning = IDLE_AFTER_TICKS;
    private boolean blocked;
    private long relitAt = -1;
    private boolean legacyLayout;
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
        partSet = Set.copyOf(parts);
        bounds = null;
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

    /** Whether recipes take a fluid that nothing can bring in: a gas port may stand where the only fluid input port goes. */
    public boolean lacksFluidInputPort() {
        return fluidView(SideMode.INPUT) != null && countPorts(PortKind.FLUID_INPUT) == 0;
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
        // the last ticks of a long fuel round down to 0, which the screens read as a fire that is out
        return burnTotal > 0 && burnLeft > 0 ? Math.max(1, MachineData.scaledProgress(burnLeft, burnTotal)) : 0;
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
        if (legacyLayout) {
            waitToComeApart(level);
            return;
        }
        firePaid = false;
        super.serverTick(level);
        if (burnLeft > 0 && !firePaid) {
            burnLeft--;
            setChanged();
        }
        ticksSinceRunning = status() == MachineStatus.RUNNING ? 0 : Math.min(ticksSinceRunning + 1, IDLE_AFTER_TICKS);
        // An underpowered machine alternates RUNNING and NO_ENERGY every few ticks; it should look like it keeps working.
        boolean craftIsOver = loopIsOneCraft() && status() != MachineStatus.NO_ENERGY;
        boolean looksWorking = ticksSinceRunning < (craftIsOver ? CRAFT_OVER_AFTER_TICKS : IDLE_AFTER_TICKS);
        // the fire is at zero for one tick between two pieces of fuel
        ticksSinceBurning = burnLeft > 0 ? 0 : Math.min(ticksSinceBurning + 1, IDLE_AFTER_TICKS);
        boolean looksBurning = ticksSinceBurning < IDLE_AFTER_TICKS;
        boolean looksBlocked = !looksWorking && status() == MachineStatus.OUTPUT_FULL;
        boolean looksOther = looksWorking != working || looksBurning != burning || looksBlocked != blocked;
        working = looksWorking;
        burning = looksBurning;
        blocked = looksBlocked;
        showFire(level);
        if (looksOther) {
            sendState();
        }
    }

    /** A machine whose block has {@link BlockStateProperties#LIT} gives light while its fire burns. */
    private void showFire(ServerLevel level) {
        BlockState state = getBlockState();
        if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT) != hot()) {
            level.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, hot()), Block.UPDATE_CLIENTS);
            relitAt = level.getGameTime();
        }
    }

    /** Whether a recipe is running; on the client, as last sent by the server. */
    public boolean working() {
        return working;
    }

    /** Whether fuel burns in a firebox, working or not; on the client, as last sent by the server. */
    public boolean burning() {
        return burning;
    }

    /** Whether the inside is hot: a fire burns, or a machine with no firebox works. */
    public boolean hot() {
        return burning || working && fireboxes == 0;
    }

    /** How lit {@code built}, a block this structure was built from, is, given how much works and burns (0 to 1): fire follows the fuel, everything else the work. */
    public float litLevel(BlockState built, float work, float fire) {
        if (built.getBlock() instanceof SmelterControllerBlock) {
            return Math.max(work, fire);
        }
        return built.getBlock() instanceof PortBlock port && port.kind() == PortKind.FIREBOX ? fire : work;
    }

    /** How {@code built} looks now. */
    public BlockState lookOf(BlockState built) {
        return lookOf(built, litLevel(built, working ? 1 : 0, burning ? 1 : 0) > 0);
    }

    public static BlockState lookOf(BlockState built, boolean isLit) {
        if (built.getBlock() instanceof MoltenChannelBlock) {
            return built.setValue(MoltenChannelBlock.MOLTEN, isLit);
        }
        if (built.getBlock() instanceof SmelterControllerBlock) {
            return built.setValue(SmelterControllerBlock.LIT, isLit);
        }
        if (built.getBlock() instanceof PortBlock) {
            return built.setValue(PortBlock.WORKING, isLit);
        }
        return built;
    }

    /** Whether a full output stops the machine; on the client, as last sent by the server. */
    public boolean blocked() {
        return blocked;
    }

    /** Whether the model has the clips of a machine its full output stops ({@link MachineClips}). */
    protected boolean hasBlockedClips() {
        return true;
    }

    /** Whether one turn of the model's loop makes one part: it then stops with the craft instead of making one more. */
    protected boolean loopIsOneCraft() {
        return false;
    }

    /** The version of the structure's shape, raised when its blocks move; 1 is what a save without one was formed with. */
    protected int layoutVersion() {
        return 1;
    }

    /** Whether this machine was formed with an earlier shape and will come apart once a player is near. */
    public boolean legacyLayout() {
        return legacyLayout;
    }

    /**
     * A machine of an earlier shape has its ports where the model no longer shows them. Its blocks cannot be rearranged
     * without making or destroying some, so it stands idle until a player comes within {@value #NOTICE_RANGE} blocks, then
     * comes apart as if its controller were broken: every block goes back, its items and fuel drop at the controller in
     * front of that player, who is told to rebuild it. Waiting for a player keeps the drops from despawning in a chunk
     * that ticks with nobody around.
     */
    private void waitToComeApart(ServerLevel level) {
        BlockPos pos = worldPosition;
        if (level.getGameTime() % 20 != 0 || !level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, NOTICE_RANGE)) {
            return;
        }
        legacyLayout = false;
        // replacing the master runs the same path as breaking it: parts restored, contents dropped
        level.setBlock(pos, original, Block.UPDATE_ALL);
        Component notice = Component.translatable("chat.arffornia." + type().id().getPath() + ".rebuild").withStyle(ChatFormatting.GOLD);
        level.players().stream()
                .filter(player -> player.distanceToSqr(pos.getCenter()) <= (double) NOTICE_RANGE * NOTICE_RANGE)
                .forEach(player -> player.sendSystemMessage(notice));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(MachineClips.controllers(this, BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).getPath()));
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

    boolean hasPart(BlockPos pos) {
        return partSet.contains(pos);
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
        if (bounds == null) {
            AABB box = new AABB(worldPosition);
            for (BlockPos pos : parts) {
                box = box.minmax(new AABB(pos));
            }
            bounds = box;
        }
        return bounds;
    }

    /** A point of the model ({@code meta.fx} of its source: px from the footprint's centre, y up, z towards the front) in the world. */
    public Vec3 modelPoint(double x, double y, double z) {
        Direction front = getBlockState().getValue(MachineBlock.FACING);
        Direction right = mirrored ? front.getClockWise() : front.getCounterClockWise();
        AABB bounds = bounds();
        Vec3 centre = bounds.getCenter();
        return new Vec3(centre.x + (right.getStepX() * x + front.getStepX() * z) / 16.0, bounds.minY + y / 16.0,
                centre.z + (right.getStepZ() * x + front.getStepZ() * z) / 16.0);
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
        if (!legacyLayout && layoutVersion() > 1) {
            tag.putInt(LAYOUT_TAG, layoutVersion());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        original = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("original"));
        List<BlockPos> loaded = new ArrayList<>();
        for (Tag entry : tag.getList("parts", Tag.TAG_INT_ARRAY)) {
            NbtUtils.readBlockPos(wrap(entry), "pos").ifPresent(loaded::add);
        }
        for (long packed : tag.getLongArray(PACKED_PARTS_TAG)) {
            loaded.add(BlockPos.of(packed));
        }
        parts = List.copyOf(loaded);
        partSet = Set.copyOf(parts);
        bounds = null;
        List<BlockPos> drives = new ArrayList<>();
        for (Tag entry : tag.getList("kineticDrives", Tag.TAG_INT_ARRAY)) {
            NbtUtils.readBlockPos(wrap(entry), "pos").ifPresent(drives::add);
        }
        kineticDrives = List.copyOf(drives);
        mirrored = tag.getBoolean("mirrored");
        units = Math.max(1, tag.getInt("units"));
        fireboxes = Math.max(0, tag.getInt("fireboxes"));
        burnLeft = Math.max(0, tag.getInt("burnLeft"));
        burnTotal = Math.max(burnLeft, tag.getInt("burnTotal"));
        if (tag.contains("fuel")) {
            fuel.deserializeNBT(registries, tag.getCompound("fuel"));
        }
        hasFluidOutput = tag.getBoolean("hasFluidOutput") && fluidOutputCapacity() > 0;
        fluidTank.setCapacity(hasFluidOutput ? fluidOutputCapacity() : 0);
        fluidTank.readFromNBT(registries, tag.getCompound("fluidTank"));
        legacyLayout = layoutVersion() > 1 && tag.getInt(LAYOUT_TAG) < layoutVersion() && !parts.isEmpty();
        readState(tag, registries);
    }

    private static CompoundTag wrap(Tag entry) {
        CompoundTag holder = new CompoundTag();
        holder.put("pos", entry);
        return holder;
    }

    /** Everything a client needs, for one that starts to see this machine; {@link #sendState} keeps it up to date. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("original", NbtUtils.writeBlockState(original));
        // half the bytes of the saved form
        tag.putLongArray(PACKED_PARTS_TAG, parts.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putBoolean("mirrored", mirrored);
        tag.putInt("units", units);
        tag.putInt("fireboxes", fireboxes);
        writeState(tag, registries);
        return tag;
    }

    /** What changes for clients while the machine is formed. Its layout does not: it goes with {@link #getUpdateTag} only. */
    protected void writeState(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("working", working);
        tag.putBoolean("burning", burning);
        tag.putBoolean("blocked", blocked);
    }

    /** Reads {@link #writeState}; also called with a save, which has none of it. */
    protected void readState(CompoundTag tag, HolderLookup.Provider registries) {
        working = tag.getBoolean("working");
        burning = tag.getBoolean("burning");
        blocked = tag.getBoolean("blocked");
    }

    /**
     * Sends {@link #writeState} to the players whose client has this chunk. One whose chunk is still on its way is left
     * out: the chunk is written when it leaves, with the state of that moment.
     */
    protected final void sendState() {
        // the game sends the whole machine along with its changed block
        if (!(level instanceof ServerLevel server) || relitAt == server.getGameTime()) {
            return;
        }
        List<ServerPlayer> watching = server.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false);
        if (watching.isEmpty()) {
            return;
        }
        Packet<?> packet = ClientboundBlockEntityDataPacket.create(this, (machine, registries) -> {
            CompoundTag tag = new CompoundTag();
            writeState(tag, registries);
            return tag;
        });
        watching.forEach(player -> player.connection.send(packet));
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        if (packet.getTag().contains(PACKED_PARTS_TAG)) {
            super.onDataPacket(connection, packet, registries);
        } else {
            readState(packet.getTag(), registries);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
