package fr.thegostsniperfr.arffornia.machine.tunnel;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineEnergyStorage;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The formed Tunnel Kiln. Items ride a conveyor from the entry to the exit and are fired on the way: each lot spends
 * exactly its recipe's time inside, and the tunnel holds one lot per segment, so a lot can enter every
 * {@code time / segments} ticks. Throughput grows with length, up to {@link #MAX_SEGMENTS}. Recipes are
 * {@code arffornia:machine} recipes of machine {@code arffornia:tunnel_kiln} with a single ingredient.
 * <p>
 * The kiln only moves while every chunk it spans is loaded and ticking: one end unloaded, or loaded at the edge of the
 * loaded area where blocks do not tick, pauses it with everything kept. It checks chunk levels, never positions. A full output or missing energy stops the whole conveyor. Items riding the conveyor
 * belong to the machine and drop with its contents when it is broken.
 */
public class TunnelKilnBlockEntity extends MultiblockMachineBlockEntity {
    public static final int MIN_SEGMENTS = 3;
    public static final int MAX_SEGMENTS = 24;
    private static final int INPUT_SLOT = 0;

    /** One lot on the conveyor: what it was made from, what it becomes, and how long it has been inside. */
    public static final class Lot {
        private final ItemStack input;
        private final List<ItemStack> results;
        private final int time;
        private final int energy;
        private int age;

        Lot(ItemStack input, List<ItemStack> results, int time, int energy, int age) {
            this.input = input;
            this.results = results;
            this.time = time;
            this.energy = energy;
            this.age = age;
        }

        public ItemStack input() {
            return input;
        }

        public int age() {
            return age;
        }

        public int time() {
            return time;
        }

        boolean done() {
            return age >= time;
        }

        CompoundTag save(HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            tag.put("input", input.save(registries));
            ListTag list = new ListTag();
            results.forEach(result -> list.add(result.save(registries)));
            tag.put("results", list);
            tag.putInt("time", time);
            tag.putInt("energy", energy);
            tag.putInt("age", age);
            return tag;
        }

        static Optional<Lot> load(CompoundTag tag, HolderLookup.Provider registries) {
            Optional<ItemStack> input = ItemStack.parse(registries, tag.getCompound("input"));
            if (input.isEmpty()) {
                return Optional.empty();
            }
            List<ItemStack> results = new ArrayList<>();
            for (Tag entry : tag.getList("results", Tag.TAG_COMPOUND)) {
                ItemStack.parse(registries, entry).ifPresent(results::add);
            }
            return Optional.of(new Lot(input.get(), results, Math.max(1, tag.getInt("time")), tag.getInt("energy"), tag.getInt("age")));
        }
    }

    private final Deque<Lot> lots = new ArrayDeque<>();
    private int sinceAdmission;
    private MachineStatus status = MachineStatus.IDLE;
    private List<ChunkPos> chunks = List.of();
    private boolean syncPending;
    private long syncedAt;

    public TunnelKilnBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TUNNEL_KILN_BE.get(), MachineTypes.TUNNEL_KILN, pos, state);
    }

    /** How many segments the tunnel has, never more than the code cap whatever the data says. */
    public int segments() {
        return Math.min(units(), MAX_SEGMENTS);
    }

    /** Ticks between two lots entering, for a recipe taking {@code time} ticks in a tunnel of {@code segments}. */
    public static int spacing(int time, int segments) {
        return Mth.positiveCeilDiv(time, Math.max(1, segments));
    }

    /** The direction items ride, from the entry to the exit. */
    public Direction along() {
        return getBlockState().getValue(MachineBlock.FACING).getOpposite();
    }

    /** Whether the conveyor moves; on the client, as last sent by the server. */
    public boolean moving() {
        return status == MachineStatus.RUNNING;
    }

    public List<Lot> lots() {
        return List.copyOf(lots);
    }

    /** The game time of the server state the client last received, to move lots between updates. */
    public long syncedAt() {
        return syncedAt;
    }

    @Override
    public void serverTick(ServerLevel level) {
        MachineStatus next = run(level);
        if (next != status) {
            status = next;
            syncPending = true;
            setChanged();
        }
        if (syncPending) {
            syncPending = false;
            syncedAt = level.getGameTime();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private MachineStatus run(ServerLevel level) {
        if (!canOperate()) {
            return MachineStatus.NOT_FORMED;
        }
        if (!Progressions.isServing(level.getServer(), linkedProgressionId())) {
            return MachineStatus.STOPPED;
        }
        if (!spannedChunksTicking(level)) {
            return MachineStatus.PAUSED;
        }
        Lot lead = lots.peekFirst();
        if (lead != null && lead.done()) {
            if (!resultsFit(lead.results, true)) {
                return MachineStatus.OUTPUT_FULL;
            }
            resultsFit(lead.results, false);
            lots.removeFirst();
            syncPending = true;
            setChanged();
        }
        MachineStatus admitted = admit(level);
        if (lots.isEmpty()) {
            return admitted;
        }
        int needed = 0;
        for (Lot lot : lots) {
            needed += MachineEnergyStorage.perTick(lot.energy, lot.time);
        }
        if (!energy().consume(needed)) {
            return MachineStatus.NO_ENERGY;
        }
        for (Lot lot : lots) {
            lot.age = Math.min(lot.age + 1, lot.time);
        }
        sinceAdmission++;
        setChanged();
        return MachineStatus.RUNNING;
    }

    /** Lets the next lot in when the tunnel has room and the last one has moved far enough; returns the idle status. */
    private MachineStatus admit(ServerLevel level) {
        ItemStack input = items().getStackInSlot(INPUT_SLOT);
        if (input.isEmpty()) {
            return MachineStatus.IDLE;
        }
        Optional<MachineRecipe> found = find(level, input);
        if (found.isEmpty()) {
            return status == MachineStatus.LOCKED ? MachineStatus.LOCKED : MachineStatus.IDLE;
        }
        MachineRecipe recipe = found.get();
        if (lots.size() >= segments() || (!lots.isEmpty() && sinceAdmission < spacing(recipe.time(), segments()))) {
            return MachineStatus.RUNNING;
        }
        int count = recipe.ingredients().getFirst().count();
        ItemStack taken = items().extractItem(INPUT_SLOT, count, false);
        lots.addLast(new Lot(taken, recipe.results().stream().map(ItemStack::copy).toList(), recipe.time(), recipe.energy(), 0));
        sinceAdmission = 0;
        syncPending = true;
        setChanged();
        return MachineStatus.RUNNING;
    }

    private Optional<MachineRecipe> find(ServerLevel level, ItemStack input) {
        MachineRecipe locked = null;
        for (RecipeHolder<MachineRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get())) {
            MachineRecipe recipe = holder.value();
            if (!recipe.machine().equals(type().id()) || recipe.ingredients().size() != 1
                    || !recipe.ingredients().getFirst().ingredient().test(input) || input.getCount() < recipe.ingredients().getFirst().count()) {
                continue;
            }
            if (!Stages.isUnlocked(level.getServer(), linkedProgressionId(), recipe.stage())) {
                locked = recipe;
                continue;
            }
            return Optional.of(recipe);
        }
        if (locked != null) {
            status = MachineStatus.LOCKED;
        }
        return Optional.empty();
    }

    private boolean resultsFit(List<ItemStack> results, boolean simulate) {
        int outputs = type().layout().outputs();
        if (results.size() > outputs) {
            return false;
        }
        for (int i = 0; i < results.size(); i++) {
            if (!items().insertItem(type().layout().outputSlot(i), results.get(i).copy(), simulate).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean spannedChunksTicking(ServerLevel level) {
        if (chunks.isEmpty()) {
            Set<ChunkPos> spanned = new LinkedHashSet<>();
            spanned.add(new ChunkPos(worldPosition));
            parts().forEach(pos -> spanned.add(new ChunkPos(pos)));
            chunks = List.copyOf(spanned);
        }
        for (ChunkPos chunk : chunks) {
            if (!level.shouldTickBlocksAt(chunk.toLong())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public MachineStatus status() {
        return status;
    }

    @Override
    protected int menuTime() {
        Lot lead = lots.peekFirst();
        return lead == null ? 0 : lead.time;
    }

    @Override
    protected int menuProgress() {
        Lot lead = lots.peekFirst();
        return lead == null ? 0 : MachineData.scaledProgress(lead.age, lead.time);
    }

    @Override
    public NonNullList<ItemStack> contents() {
        NonNullList<ItemStack> stacks = super.contents();
        lots.forEach(lot -> stacks.add(lot.input.copy()));
        return stacks;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("lots", saveLots(registries));
        tag.putInt("sinceAdmission", sinceAdmission);
    }

    private ListTag saveLots(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        lots.forEach(lot -> list.add(lot.save(registries)));
        return list;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lots.clear();
        for (Tag entry : tag.getList("lots", Tag.TAG_COMPOUND)) {
            Lot.load((CompoundTag) entry, registries).ifPresent(lots::addLast);
        }
        sinceAdmission = tag.getInt("sinceAdmission");
        if (tag.contains("status")) {
            status = MachineStatus.byOrdinal(tag.getInt("status"));
            syncedAt = tag.getLong("syncedAt");
        }
        chunks = List.of();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("lots", saveLots(registries));
        tag.putInt("status", status.ordinal());
        tag.putLong("syncedAt", syncedAt);
        return tag;
    }
}
