package fr.thegostsniperfr.arffornia.compat.mekanism;

import mekanism.api.Action;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.TileEntityChemicalTank;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;
import java.util.Objects;

/**
 * GameTest and scene access to Mekanism; only called with Mekanism loaded, through its own capability object rather than ours.
 * Every GameTest class is loaded without Mekanism too, by {@code make perf}: none may name a Mekanism type.
 */
public final class MekanismTestSupport {
    public enum Gas {
        OXYGEN, HYDROGEN, NUCLEAR_WASTE;

        private ChemicalStack stack(long amount) {
            return switch (this) {
                case OXYGEN -> MekanismChemicals.OXYGEN.asStack(amount);
                case HYDROGEN -> MekanismChemicals.HYDROGEN.asStack(amount);
                case NUCLEAR_WASTE -> MekanismChemicals.NUCLEAR_WASTE.asStack(amount);
            };
        }
    }

    private MekanismTestSupport() {
    }

    /** A basic chemical tank of Mekanism that sends its gas out of its front, towards {@code front}. */
    public static void placeSource(ServerLevel level, BlockPos pos, Direction front, Gas gas, long amount) {
        level.setBlock(pos, MekanismBlocks.BASIC_CHEMICAL_TANK.defaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, front), Block.UPDATE_ALL);
        TileEntityChemicalTank tank = (TileEntityChemicalTank) level.getBlockEntity(pos);
        Objects.requireNonNull(tank).getChemicalTank().setStack(gas.stack(amount));
        ConfigInfo sides = Objects.requireNonNull(tank.getConfig().getConfig(TransmissionType.CHEMICAL));
        sides.setDataType(DataType.OUTPUT, RelativeSide.FRONT);
        sides.setEjecting(true);
    }

    /** The lang keys of what the infuser at {@code pos}, left with carbon in it, says of {@code stack}. */
    public static List<String> refusedByACarbonInfuser(ServerLevel level, BlockPos pos, ItemStack stack) {
        return refused(level, pos, MekanismChemicals.CARBON.asStack(30), stack);
    }

    /** The lang keys of what the infuser at {@code pos}, left with redstone in it, says of {@code stack}. */
    public static List<String> refusedByARedstoneInfuser(ServerLevel level, BlockPos pos, ItemStack stack) {
        return refused(level, pos, MekanismChemicals.REDSTONE.asStack(30), stack);
    }

    private static List<String> refused(ServerLevel level, BlockPos pos, ChemicalStack left, ItemStack stack) {
        level.setBlock(pos, MekanismBlocks.METALLURGIC_INFUSER.defaultState(), Block.UPDATE_ALL);
        TileEntityMetallurgicInfuser infuser = (TileEntityMetallurgicInfuser) Objects.requireNonNull(level.getBlockEntity(pos));
        infuser.infusionTank.setStack(left);
        return InfuserLeftover.refusal(level, infuser, stack).stream().map(line -> ((TranslatableContents) line.getContents()).getKey()).toList();
    }

    public static boolean exposesGas(ServerLevel level, BlockPos port, Direction face) {
        return handler(level, port, face) != null;
    }

    /** How much of {@code amount} went in. */
    public static long insert(ServerLevel level, BlockPos port, Direction face, Gas gas, long amount) {
        return amount - Objects.requireNonNull(handler(level, port, face)).insertChemical(gas.stack(amount), Action.EXECUTE).getAmount();
    }

    /** How much came out; whatever came out must be {@code gas}. */
    public static long extract(ServerLevel level, BlockPos port, Direction face, Gas gas, long amount) {
        ChemicalStack out = Objects.requireNonNull(handler(level, port, face)).extractChemical(amount, Action.EXECUTE);
        if (!out.isEmpty() && !ChemicalStack.isSameChemical(out, gas.stack(1))) {
            throw new IllegalStateException("expected " + gas + ", got " + out);
        }
        return out.getAmount();
    }

    /** What the port shows of the tank: how much of {@code gas}, 0 when it holds another one. */
    public static long stored(ServerLevel level, BlockPos port, Direction face, Gas gas) {
        ChemicalStack stack = Objects.requireNonNull(handler(level, port, face)).getChemicalInTank(0);
        return stack.isEmpty() || !ChemicalStack.isSameChemical(stack, gas.stack(1)) ? 0 : stack.getAmount();
    }

    public static long capacity(ServerLevel level, BlockPos port, Direction face) {
        return Objects.requireNonNull(handler(level, port, face)).getChemicalTankCapacity(0);
    }

    /** Mekanism's basic chemical tank as an item, holding {@code amount} of {@code gas}. */
    public static ItemStack container(Gas gas, long amount) {
        ItemStack stack = new ItemStack(MekanismBlocks.BASIC_CHEMICAL_TANK.getItemHolder());
        if (amount > 0) {
            Objects.requireNonNull(stack.getCapability(Capabilities.CHEMICAL.item())).setChemicalInTank(0, gas.stack(amount));
        }
        return stack;
    }

    /** Mekanism shows no gas on a stack of several containers. */
    public static long held(ItemStack containers) {
        return Objects.requireNonNull(containers.copyWithCount(1).getCapability(Capabilities.CHEMICAL.item())).getChemicalInTank(0).getAmount();
    }

    private static IChemicalHandler handler(ServerLevel level, BlockPos port, Direction face) {
        return level.getCapability(Capabilities.CHEMICAL.block(), port, face);
    }
}
