package fr.thegostsniperfr.arffornia.machine.settling;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.CuboidShape;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

/**
 * The formed Settling Tank. Its tank holds {@link #MB_PER_BLOCK} per block of interior, so capacity follows the size
 * the player built, up to {@link #MAX_SIZE}. Lava left in it settles out slag into the slag slot every
 * {@link #SETTLE_TICKS}: one piece per started block of lava, at most {@link #MAX_SLAG_PER_SETTLE}, each taking
 * {@link #LAVA_PER_SLAG} of the lava. Past that, a bigger tank only stores more. Breaking the tank loses its fluid.
 */
public class SettlingTankBlockEntity extends MultiblockMachineBlockEntity {
    public static final CuboidShape.Size MAX_SIZE = new CuboidShape.Size(9, 9, 9);
    public static final int MAX_INTERIOR = (MAX_SIZE.width() - 2) * (MAX_SIZE.height() - 2) * (MAX_SIZE.depth() - 2);
    public static final int MB_PER_BLOCK = 16_000;
    public static final int SETTLE_TICKS = 200;
    public static final int LAVA_PER_SLAG = 250;
    public static final int MAX_SLAG_PER_SETTLE = 4;
    public static final int SLAG_SLOT = 0;
    private static final int SYNC_TICKS = 10;

    private final FluidTank tank = new FluidTank(0) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            syncPending = true;
        }
    };
    private final IFluidHandler inputView = new TankView(tank, true);
    private final IFluidHandler outputView = new TankView(tank, false);
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case SettlingTankMenu.AMOUNT_LOW -> MachineData.low(tank.getFluidAmount());
                case SettlingTankMenu.AMOUNT_HIGH -> MachineData.high(tank.getFluidAmount());
                case SettlingTankMenu.CAPACITY_LOW -> MachineData.low(tank.getCapacity());
                case SettlingTankMenu.CAPACITY_HIGH -> MachineData.high(tank.getCapacity());
                case SettlingTankMenu.FLUID -> BuiltInRegistries.FLUID.getId(tank.getFluid().getFluid());
                case SettlingTankMenu.PROGRESS -> MachineData.scaledProgress(settleProgress, SETTLE_TICKS);
                case SettlingTankMenu.STATUS -> status.ordinal();
                case SettlingTankMenu.WIDTH -> size().width();
                case SettlingTankMenu.HEIGHT -> size().height();
                case SettlingTankMenu.DEPTH -> size().depth();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return SettlingTankMenu.DATA_COUNT;
        }
    };
    private int settleProgress;
    private MachineStatus status = MachineStatus.IDLE;
    private boolean syncPending;

    public SettlingTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SETTLING_TANK_BE.get(), MachineTypes.SETTLING_TANK, pos, state);
    }

    /** Slag settled from {@code lava} mB in one cycle. */
    public static int slagPerSettle(int lava) {
        return Math.min(MAX_SLAG_PER_SETTLE, Math.min(lava / LAVA_PER_SLAG, Mth.positiveCeilDiv(lava, MB_PER_BLOCK)));
    }

    /** The outer size, width across the front, height, depth away from it. */
    public CuboidShape.Size size() {
        AABB box = bounds();
        int x = (int) Math.round(box.getXsize());
        int y = (int) Math.round(box.getYsize());
        int z = (int) Math.round(box.getZsize());
        Direction facing = getBlockState().getValue(MachineBlock.FACING);
        return facing.getAxis() == Direction.Axis.Z ? new CuboidShape.Size(x, y, z) : new CuboidShape.Size(z, y, x);
    }

    /** Blocks of interior, capped so a tank never holds more than one of {@link #MAX_SIZE}. */
    public int interiorVolume() {
        if (parts().isEmpty()) {
            return 0;
        }
        CuboidShape.Size size = size();
        int volume = Math.max(0, size.width() - 2) * Math.max(0, size.height() - 2) * Math.max(0, size.depth() - 2);
        return Math.min(volume, MAX_INTERIOR);
    }

    public FluidTank tank() {
        return tank;
    }

    @Override
    protected void onFormed() {
        tank.setCapacity(interiorVolume() * MB_PER_BLOCK);
    }

    @Nullable
    @Override
    public IFluidHandler fluidView(SideMode mode) {
        return switch (mode) {
            case INPUT -> inputView;
            case OUTPUT -> outputView;
            case BOTH -> tank;
            case NONE -> null;
        };
    }

    @Override
    public void serverTick(ServerLevel level) {
        MachineStatus next = settle(level);
        if (next != status) {
            status = next;
            setChanged();
        }
        if (syncPending && level.getGameTime() % SYNC_TICKS == 0) {
            syncPending = false;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private MachineStatus settle(ServerLevel level) {
        if (!canOperate()) {
            settleProgress = 0;
            return MachineStatus.NOT_FORMED;
        }
        if (!Progressions.isServing(level.getServer(), linkedProgressionId())) {
            settleProgress = 0;
            return MachineStatus.STOPPED;
        }
        FluidStack fluid = tank.getFluid();
        int slag = fluid.is(FluidTags.LAVA) ? slagPerSettle(fluid.getAmount()) : 0;
        if (slag == 0) {
            settleProgress = 0;
            return MachineStatus.IDLE;
        }
        ItemStack settled = new ItemStack(ModItems.SLAG.get(), slag);
        if (!items().insertItem(SLAG_SLOT, settled, true).isEmpty()) {
            return MachineStatus.OUTPUT_FULL;
        }
        if (++settleProgress >= SETTLE_TICKS) {
            settleProgress = 0;
            items().insertItem(SLAG_SLOT, settled, false);
            tank.drain(slag * LAVA_PER_SLAG, IFluidHandler.FluidAction.EXECUTE);
        }
        setChanged();
        return MachineStatus.RUNNING;
    }

    @Override
    public MachineStatus status() {
        return status;
    }

    @Override
    protected void writeMenuData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new SettlingTankMenu(containerId, inventory, this, data);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("tank", tank.writeToNBT(registries, new CompoundTag()));
        tag.putInt("settleProgress", settleProgress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tank.setCapacity(interiorVolume() * MB_PER_BLOCK);
        tank.readFromNBT(registries, tag.getCompound("tank"));
        settleProgress = tag.getInt("settleProgress");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("tank", tank.writeToNBT(registries, new CompoundTag()));
        return tag;
    }

    /** One direction of the tank: a fluid input port may only fill it, an output port only drain it. */
    private record TankView(FluidTank tank, boolean fills) implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int index) {
            return tank.getFluid();
        }

        @Override
        public int getTankCapacity(int index) {
            return tank.getCapacity();
        }

        @Override
        public boolean isFluidValid(int index, FluidStack stack) {
            return fills && tank.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return fills ? tank.fill(resource, action) : 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return fills ? FluidStack.EMPTY : tank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return fills ? FluidStack.EMPTY : tank.drain(maxDrain, action);
        }
    }
}
