package fr.thegostsniperfr.arffornia.machine.heliostat;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStat;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStats;
import fr.thegostsniperfr.arffornia.progression.MergedProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionLinked;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The Heliostat Field's receiver (spec 022): the list of its mirrors (at most {@link MachineStat#MAX_MIRRORS}), a water
 * tank and a steam tank. Once per second it rechecks one mirror (round-robin, at most {@link MirrorCheck#MAX_READS}
 * block reads), turns the valid mirrors, the sun and the weather into heat under the receiver's hard cap, boils water
 * into {@code arffornia:steam} and pushes it into the blocks around it. After loading, every mirror counts as not valid
 * until checked, and a mirror whose chunk unloads stops counting at once without being read.
 */
public class ReceiverBlockEntity extends BlockEntity implements ProgressionLinked {
    public static final int WATER_CAPACITY = 8_000;
    public static final int STEAM_CAPACITY = 8_000;
    public static final int TICKS_PER_UPDATE = 20;

    public enum LinkResult { LINKED, ALREADY_LINKED, TOO_FAR, FULL, NOT_A_MIRROR, NOT_YOURS }

    public record Link(LinkResult result, MirrorCheck.Result check) {
    }

    /** A linked mirror as the renderer sees it. */
    public record MirrorView(BlockPos pos, boolean valid) {
    }

    private static final class Mirror {
        private final BlockPos pos;
        private boolean valid;

        private Mirror(BlockPos pos, boolean valid) {
            this.pos = pos;
            this.valid = valid;
        }
    }

    private final List<Mirror> mirrors = new ArrayList<>();
    private final FluidTank water = new FluidTank(WATER_CAPACITY, stack -> stack.is(FluidTags.WATER)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final FluidTank steam = new FluidTank(STEAM_CAPACITY, stack -> stack.is(ModFluids.STEAM_TAG)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final IFluidHandler ports = new Ports();
    private final Map<Direction, BlockCapabilityCache<IFluidHandler, Direction>> neighbours = new EnumMap<>(Direction.class);
    private long fieldId;
    private long progressionId = ModAttachments.NO_PROGRESSION;
    private int cursor;
    private boolean revalidateAll = true;
    private double heat;
    private double steamRemainder;
    private long checks;
    private int lastCheckReads;
    private MirrorCheck.Result lastCheckResult = MirrorCheck.Result.NOT_LINKED;

    public ReceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HELIOSTAT_RECEIVER_BE.get(), pos, state);
    }

    public void serverTick(ServerLevel level) {
        if (Math.floorMod(level.getGameTime() + worldPosition.asLong(), TICKS_PER_UPDATE) == 0) {
            update(level);
        }
    }

    /** One second of work. Public so the budget GameTest can time it. */
    public void update(ServerLevel level) {
        boolean validityChanged = false;
        if (revalidateAll) {
            for (int i = 0; i < mirrors.size(); i++) {
                validityChanged |= recheck(level, i);
            }
            revalidateAll = false;
        } else {
            for (Mirror mirror : mirrors) {
                if (mirror.valid && !level.isLoaded(mirror.pos)) {
                    mirror.valid = false;
                    validityChanged = true;
                }
            }
            if (!mirrors.isEmpty()) {
                cursor = cursor % mirrors.size();
                validityChanged |= recheck(level, cursor);
                cursor = (cursor + 1) % mirrors.size();
            }
        }
        MachineStats stats = stats();
        heat = heat(stats, SkyConditions.of(level));
        boil(stats);
        pushSteam(level);
        boolean lit = heat > 0;
        if (getBlockState().getValue(ReceiverBlock.LIT) != lit) {
            level.setBlock(worldPosition, getBlockState().setValue(ReceiverBlock.LIT, lit), Block.UPDATE_CLIENTS);
        }
        if (validityChanged) {
            sync();
        }
    }

    private boolean recheck(ServerLevel level, int index) {
        Mirror mirror = mirrors.get(index);
        MirrorCheck.Outcome outcome = MirrorCheck.check(level, level::isLoaded, worldPosition, fieldId(), mirror.pos);
        checks++;
        lastCheckReads = outcome.reads();
        lastCheckResult = outcome.result();
        boolean valid = outcome.result() == MirrorCheck.Result.VALID;
        boolean changed = valid != mirror.valid;
        mirror.valid = valid;
        return changed;
    }

    private MachineStats stats() {
        return MachineStats.of(getBlockState().getBlock());
    }

    private int maxMirrors(MachineStats stats) {
        return (int) stats.get(MachineStat.MAX_MIRRORS);
    }

    private double heat(MachineStats stats, SkyConditions.Sky sky) {
        int counted = Math.min(validMirrors(), maxMirrors(stats));
        double weather = HeliostatMath.weatherFactor(sky.rain(), sky.thunder(),
                stats.get(MachineStat.RAIN_FACTOR), stats.get(MachineStat.THUNDER_FACTOR));
        double raw = counted * stats.get(MachineStat.MIRROR_HEAT) * sky.sun() * weather;
        return HeliostatMath.cappedHeat(raw, stats.get(MachineStat.HEAT_CAP));
    }

    private void boil(MachineStats stats) {
        double wanted = heat * stats.get(MachineStat.STEAM_PER_HEAT) + steamRemainder;
        int boiled = Math.min((int) wanted, Math.min(water.getFluidAmount(), steam.getSpace()));
        steamRemainder = boiled == (int) wanted ? wanted - boiled : 0;
        if (boiled > 0) {
            water.drain(boiled, IFluidHandler.FluidAction.EXECUTE);
            steam.fill(new FluidStack(ModFluids.STEAM.get(), boiled), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    private void pushSteam(ServerLevel level) {
        for (Direction side : Direction.values()) {
            if (steam.isEmpty()) {
                return;
            }
            IFluidHandler target = neighbours.computeIfAbsent(side, direction -> BlockCapabilityCache.create(
                    Capabilities.FluidHandler.BLOCK, level, worldPosition.relative(direction), direction.getOpposite())).getCapability();
            if (target != null) {
                int accepted = target.fill(steam.getFluid().copy(), IFluidHandler.FluidAction.EXECUTE);
                steam.drain(accepted, IFluidHandler.FluidAction.EXECUTE);
            }
        }
    }

    /** The team the receiver belongs to; {@link ModAttachments#NO_PROGRESSION} for one placed before ownership. */
    public long progressionId() {
        return progressionId;
    }

    public void claim(long progressionId) {
        this.progressionId = progressionId;
        setChanged();
    }

    @Override
    public long linkedProgression() {
        return progressionId;
    }

    @Override
    public void linkToProgression(long progressionId) {
        claim(progressionId);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            MergedProgressions.loaded(serverLevel, this);
        }
    }

    /** Links the mirror at {@code mirrorPos} to this receiver, taking it from the receiver it served before. */
    public Link link(ServerLevel level, BlockPos mirrorPos) {
        if (!(level.getBlockEntity(mirrorPos) instanceof MirrorBlockEntity mirror)) {
            return new Link(LinkResult.NOT_A_MIRROR, MirrorCheck.Result.NOT_LINKED);
        }
        if (!MirrorCheck.withinReach(worldPosition, mirrorPos)) {
            return new Link(LinkResult.TOO_FAR, MirrorCheck.Result.TOO_FAR);
        }
        int index = indexOf(mirrorPos);
        if (index >= 0 && mirror.servesField(worldPosition, fieldId())) {
            return new Link(LinkResult.ALREADY_LINKED, mirrors.get(index).valid ? MirrorCheck.Result.VALID : MirrorCheck.Result.NOT_LINKED);
        }
        if (index < 0 && mirrors.size() >= maxMirrors(stats())) {
            return new Link(LinkResult.FULL, MirrorCheck.Result.NOT_LINKED);
        }
        mirror.receiver().filter(previous -> !previous.equals(worldPosition)).filter(level::isLoaded).ifPresent(previous -> {
            if (level.getBlockEntity(previous) instanceof ReceiverBlockEntity other) {
                other.mirrorRemoved(mirrorPos);
            }
        });
        mirror.link(worldPosition, fieldId());
        if (index < 0) {
            mirrors.add(new Mirror(mirrorPos.immutable(), false));
            index = mirrors.size() - 1;
        }
        recheck(level, index);
        setChanged();
        sync();
        return new Link(LinkResult.LINKED, lastCheckResult);
    }

    /** Called when a mirror of this field is broken or linked elsewhere; it stops counting at once. */
    public void mirrorRemoved(BlockPos mirrorPos) {
        int index = indexOf(mirrorPos);
        if (index < 0) {
            return;
        }
        mirrors.remove(index);
        if (cursor > index) {
            cursor--;
        }
        setChanged();
        sync();
    }

    void unlinkLoadedMirrors() {
        if (level == null) {
            return;
        }
        for (Mirror mirror : mirrors) {
            if (level.isLoaded(mirror.pos) && level.getBlockEntity(mirror.pos) instanceof MirrorBlockEntity entity
                    && entity.servesField(worldPosition, fieldId)) {
                entity.unlink();
            }
        }
    }

    private int indexOf(BlockPos pos) {
        for (int i = 0; i < mirrors.size(); i++) {
            if (mirrors.get(i).pos.equals(pos)) {
                return i;
            }
        }
        return -1;
    }

    /** This field's generation: a receiver placed again starts a new field, which its old mirrors do not serve. */
    public long fieldId() {
        if (fieldId == 0) {
            while (fieldId == 0) {
                fieldId = level != null ? level.random.nextLong() : System.nanoTime();
            }
            setChanged();
        }
        return fieldId;
    }

    private void sync() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public int linkedMirrors() {
        return mirrors.size();
    }

    public int validMirrors() {
        int valid = 0;
        for (Mirror mirror : mirrors) {
            if (mirror.valid) {
                valid++;
            }
        }
        return valid;
    }

    public List<MirrorView> mirrorViews() {
        return mirrors.stream().map(mirror -> new MirrorView(mirror.pos, mirror.valid)).toList();
    }

    public double heat() {
        return heat;
    }

    public long checks() {
        return checks;
    }

    public int lastCheckReads() {
        return lastCheckReads;
    }

    public FluidTank water() {
        return water;
    }

    public FluidTank steam() {
        return steam;
    }

    public IFluidHandler ports() {
        return ports;
    }

    public Component statusLine() {
        MachineStats stats = stats();
        return Component.translatable("chat.arffornia.heliostat.receiver_status", validMirrors(), mirrors.size(), maxMirrors(stats),
                Math.round(heat), Math.round(stats.get(MachineStat.HEAT_CAP)), water.getFluidAmount(), steam.getFluidAmount());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLongArray("mirrors", mirrors.stream().mapToLong(mirror -> mirror.pos.asLong()).toArray());
        tag.putLong("fieldId", fieldId);
        tag.putLong("progressionId", progressionId);
        tag.putInt("cursor", cursor);
        tag.put("water", water.writeToNBT(registries, new CompoundTag()));
        tag.put("steam", steam.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mirrors.clear();
        long[] positions = tag.getLongArray("mirrors");
        byte[] valid = tag.getByteArray("valid");
        for (int i = 0; i < positions.length; i++) {
            mirrors.add(new Mirror(BlockPos.of(positions[i]), i < valid.length && valid[i] != 0));
        }
        fieldId = tag.getLong("fieldId");
        progressionId = tag.contains("progressionId") ? tag.getLong("progressionId") : ModAttachments.NO_PROGRESSION;
        cursor = tag.getInt("cursor");
        water.readFromNBT(registries, tag.getCompound("water"));
        steam.readFromNBT(registries, tag.getCompound("steam"));
        revalidateAll = true;
    }

    /** What the client renderer needs: the mirrors and which of them are lit. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLongArray("mirrors", mirrors.stream().mapToLong(mirror -> mirror.pos.asLong()).toArray());
        byte[] valid = new byte[mirrors.size()];
        for (int i = 0; i < valid.length; i++) {
            valid[i] = (byte) (mirrors.get(i).valid ? 1 : 0);
        }
        tag.putByteArray("valid", valid);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Water goes in, steam comes out; nothing else is accepted. */
    private final class Ports implements IFluidHandler {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? water.getFluid() : steam.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? water.getCapacity() : steam.getCapacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 ? water.isFluidValid(stack) : steam.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return water.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return steam.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return steam.drain(maxDrain, action);
        }
    }
}
