package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.SideConfig;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * One block of a formed structure: the block it replaced, the master it belongs to and, for a port, which faces let
 * items, energy or fluids through.
 */
public class MultiblockPartBlockEntity extends BlockEntity {
    private BlockState original = Blocks.AIR.defaultBlockState();
    private BlockPos master = BlockPos.ZERO;
    @Nullable
    private PortKind port;
    @Nullable
    private SideConfig sides;

    public MultiblockPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MULTIBLOCK_PART_BE.get(), pos, state);
    }

    void formed(BlockState original, BlockPos master) {
        this.original = original;
        this.master = master;
        this.port = original.getBlock() instanceof PortBlock portBlock ? portBlock.kind() : null;
        this.sides = sidesOf(original);
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** The mouth of a port is open, its other sides are not; a port from before ports had a mouth is open all round. */
    @Nullable
    private static SideConfig sidesOf(BlockState original) {
        if (!(original.getBlock() instanceof PortBlock port)) {
            return null;
        }
        SideConfig sides = new SideConfig(port.kind().sideCycle());
        return original.getValue(PortBlock.EVERY_SIDE) ? sides : sides.only(port.mouth(original));
    }

    public BlockState original() {
        return original;
    }

    public BlockPos master() {
        return master;
    }

    public boolean belongsTo(BlockPos masterPos) {
        return master.equals(masterPos);
    }

    public Optional<PortKind> port() {
        return Optional.ofNullable(port);
    }

    /** Switches the port's {@code face} to its next mode; empty when this part is not a port. */
    public Optional<SideMode> cycleSide(Direction face) {
        if (sides == null) {
            return Optional.empty();
        }
        SideMode mode = sides.cycle(face);
        setChanged();
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
            // a pipe draws its joint when its neighbour changes, and players see which sides are open
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return Optional.of(mode);
    }

    /**
     * The way from a hopper, a pipe, a belt or a funnel at {@code pos} to a formed port that is closed on the side they touch.
     * A hopper only counts what it draws from and gives to; another block that already has an open port is where it should be.
     */
    public static Optional<Direction> closedPortBeside(BlockGetter level, BlockPos pos) {
        BlockEntity carrier = level.getBlockEntity(pos);
        if (carrier == null || carrier instanceof MultiblockPartBlockEntity || carrier instanceof MachineBlockEntity || carrier instanceof FormsInPlace
                || carrier instanceof Container && !(carrier instanceof Hopper)) {
            return Optional.empty();
        }
        List<Direction> ways = carrier instanceof Hopper ? List.of(Direction.UP, level.getBlockState(pos).getOptionalValue(HopperBlock.FACING).orElse(Direction.DOWN)) : List.of(Direction.values());
        Optional<Direction> closed = Optional.empty();
        for (Direction way : ways) {
            if (level.getBlockEntity(pos.relative(way)) instanceof MultiblockPartBlockEntity part && part.port().isPresent()) {
                if (part.side(way.getOpposite()) == SideMode.NONE) {
                    closed = closed.or(() -> Optional.of(way));
                } else if (!(carrier instanceof Hopper)) {
                    return Optional.empty();
                }
            }
        }
        return closed;
    }

    /** A port is reached through its faces only: a query without a face gets nothing, so a switched-off face cannot be bypassed. */
    public SideMode side(@Nullable Direction face) {
        if (face == null || sides == null) {
            return SideMode.NONE;
        }
        return sides.get(face);
    }

    /** Whether the hopper under this port only feeds a Firebox: anything but fuel would stay in it and hold back the fuel behind. */
    boolean isOverAFireboxHopper() {
        if (level == null) {
            return false;
        }
        BlockPos below = worldPosition.below();
        BlockState hopper = level.getBlockState(below);
        if (!hopper.is(Blocks.HOPPER)) {
            return false;
        }
        BlockPos fed = below.relative(hopper.getValue(HopperBlock.FACING));
        return level.isLoaded(fed) && (level.getBlockState(fed).is(ModBlocks.FIREBOX.get())
                || level.getBlockEntity(fed) instanceof MultiblockPartBlockEntity part && part.port == PortKind.FIREBOX);
    }

    @Nullable
    public IItemHandler items(@Nullable Direction face) {
        SideMode mode = side(face);
        return port != null && port.carriesItems() && mode != SideMode.NONE ? new PortItemHandler(this, port, mode, face) : null;
    }

    @Nullable
    public IEnergyStorage energy(@Nullable Direction face) {
        SideMode mode = side(face);
        return port != null && port.carriesEnergy() && mode != SideMode.NONE ? new PortEnergyStorage(this, mode) : null;
    }

    @Nullable
    public IFluidHandler fluids(@Nullable Direction face) {
        SideMode mode = side(face);
        return port != null && port.carriesFluids() && mode != SideMode.NONE ? new PortFluidHandler(this, mode) : null;
    }

    /** The fuel slot or the tank behind this port for a player who uses it: a hand reaches a port from any side, as on the quay. */
    @Nullable
    IItemHandler itemsByHand() {
        return port != null && port.carriesItems() ? new PortItemHandler(this, port, port.sideCycle().getFirst(), null) : null;
    }

    /** See {@link #itemsByHand()}. */
    @Nullable
    IFluidHandler fluidsByHand() {
        return port != null && port.carriesFluids() ? new PortFluidHandler(this, port.sideCycle().getFirst()) : null;
    }

    /** The master this part belongs to, when it is loaded and still lists this part. Never loads a chunk. */
    @Nullable
    public MultiblockMachineBlockEntity machine() {
        return level != null && level.isLoaded(master) ? owner() : null;
    }

    /** The master even when its chunk is not loaded: taking a structure apart must not leave a working machine with a hole. */
    @Nullable
    MultiblockMachineBlockEntity owner() {
        return level != null && level.getBlockEntity(master) instanceof MultiblockMachineBlockEntity machine
                && machine.parts().contains(worldPosition) ? machine : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("original", NbtUtils.writeBlockState(original));
        tag.put("master", NbtUtils.writeBlockPos(master));
        if (sides != null) {
            tag.put("sides", sides.save());
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put("original", NbtUtils.writeBlockState(original));
        tag.put("master", NbtUtils.writeBlockPos(master));
        if (sides != null) {
            tag.put("sides", sides.save());
        }
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        original = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("original"));
        master = NbtUtils.readBlockPos(tag, "master").orElse(BlockPos.ZERO);
        port = original.getBlock() instanceof PortBlock portBlock ? portBlock.kind() : null;
        sides = sidesOf(original);
        if (sides != null) {
            sides.load(tag.getCompound("sides"));
        }
    }
}
