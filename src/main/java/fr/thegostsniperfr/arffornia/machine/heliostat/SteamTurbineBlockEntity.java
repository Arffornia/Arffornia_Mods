package fr.thegostsniperfr.arffornia.machine.heliostat;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStat;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.EnumMap;
import java.util.Map;

/**
 * Turns steam into FE: at most {@link MachineStat#TURBINE_STEAM_PER_TICK} mB per tick, each worth
 * {@link MachineStat#TURBINE_FE_PER_STEAM} FE, so its output per tick is capped whatever feeds it. Cables may pull its
 * buffer; it also pushes into every neighbour that accepts FE.
 */
public class SteamTurbineBlockEntity extends BlockEntity {
    public static final int STEAM_CAPACITY = 8_000;
    public static final int ENERGY_CAPACITY = 40_000;
    private static final int STOPPED_AFTER_TICKS = 20;

    private final FluidTank steam = new FluidTank(STEAM_CAPACITY, stack -> stack.is(ModFluids.STEAM_TAG)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final Buffer energy = new Buffer();
    private final Map<Direction, BlockCapabilityCache<IEnergyStorage, Direction>> neighbours = new EnumMap<>(Direction.class);
    private int lastFePerTick;
    private int ticksSinceBurn = STOPPED_AFTER_TICKS;

    public SteamTurbineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STEAM_TURBINE_BE.get(), pos, state);
    }

    public void serverTick(ServerLevel level) {
        MachineStats stats = MachineStats.of(getBlockState().getBlock());
        int fePerSteam = (int) stats.get(MachineStat.TURBINE_FE_PER_STEAM);
        int burn = Math.min(steam.getFluidAmount(), (int) stats.get(MachineStat.TURBINE_STEAM_PER_TICK));
        if (fePerSteam > 0) {
            burn = Math.min(burn, (energy.getMaxEnergyStored() - energy.getEnergyStored()) / fePerSteam);
        } else {
            burn = 0;
        }
        if (burn > 0) {
            steam.drain(burn, IFluidHandler.FluidAction.EXECUTE);
            energy.generate(burn * fePerSteam);
        }
        lastFePerTick = burn * fePerSteam;
        pushEnergy(level);
        ticksSinceBurn = burn > 0 ? 0 : Math.min(ticksSinceBurn + 1, STOPPED_AFTER_TICKS);
        // steam that comes in small lots must not make the turbine stutter
        boolean powered = ticksSinceBurn < STOPPED_AFTER_TICKS;
        if (getBlockState().getValue(SteamTurbineBlock.POWERED) != powered) {
            level.setBlock(worldPosition, getBlockState().setValue(SteamTurbineBlock.POWERED, powered), Block.UPDATE_CLIENTS);
        }
    }

    private void pushEnergy(ServerLevel level) {
        for (Direction side : Direction.values()) {
            if (energy.getEnergyStored() <= 0) {
                return;
            }
            IEnergyStorage target = neighbours.computeIfAbsent(side, direction -> BlockCapabilityCache.create(
                    Capabilities.EnergyStorage.BLOCK, level, worldPosition.relative(direction), direction.getOpposite())).getCapability();
            if (target != null && target.canReceive()) {
                int accepted = target.receiveEnergy(energy.getEnergyStored(), false);
                energy.extractEnergy(accepted, false);
            }
        }
    }

    public FluidTank steam() {
        return steam;
    }

    public IEnergyStorage energy() {
        return energy;
    }

    public int lastFePerTick() {
        return lastFePerTick;
    }

    public Component statusLine() {
        return Component.translatable("chat.arffornia.heliostat.turbine_status", lastFePerTick,
                energy.getEnergyStored(), energy.getMaxEnergyStored(), steam.getFluidAmount(), steam.getCapacity());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("steam", steam.writeToNBT(registries, new CompoundTag()));
        tag.putInt("energy", energy.getEnergyStored());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        steam.readFromNBT(registries, tag.getCompound("steam"));
        energy.set(tag.getInt("energy"));
    }

    /** Cables may only pull; the turbine fills it itself. */
    private final class Buffer extends EnergyStorage {
        Buffer() {
            super(ENERGY_CAPACITY, 0, ENERGY_CAPACITY);
        }

        void generate(int amount) {
            energy = Math.min(capacity, energy + amount);
            setChanged();
        }

        void set(int value) {
            energy = Mth.clamp(value, 0, capacity);
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            int extracted = super.extractEnergy(toExtract, simulate);
            if (extracted > 0 && !simulate) {
                setChanged();
            }
            return extracted;
        }
    }
}
