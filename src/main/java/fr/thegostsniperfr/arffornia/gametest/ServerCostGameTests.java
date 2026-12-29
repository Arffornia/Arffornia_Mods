package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * What hoppers and pipes ask on every tick must not grow with the size of the structure, the recipe list or the chunks
 * around. Each test compares two calls timed side by side, never a time of its own, so a slow machine changes nothing.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ServerCostGameTests {
    private static final String BATCH = "server_cost";
    private static final int ROUNDS = 40;

    private ServerCostGameTests() {
    }

    /** The best round of {@code calls} runs, in nanoseconds per run: what the code costs when nothing disturbs it. */
    private static double nanos(int calls, Runnable work) {
        double best = Double.MAX_VALUE;
        for (int round = 0; round < ROUNDS; round++) {
            long started = System.nanoTime();
            for (int call = 0; call < calls; call++) {
                work.run();
            }
            best = Math.min(best, (System.nanoTime() - started) / (double) calls);
        }
        return best;
    }

    private static String shown(double nanos) {
        return String.format("%.0f ns", nanos);
    }

    @GameTest(template = "platform_tank", batch = BATCH)
    public static void aPortOfTheLargestTankAnswersAsFastWhereverItStandsInTheList(GameTestHelper helper) {
        SettlingTankBlockEntity tank = SettlingTankGameTests.largest(helper);
        MultiblockPartBlockEntity first = (MultiblockPartBlockEntity) helper.getLevel().getBlockEntity(tank.parts().getFirst());
        MultiblockPartBlockEntity last = (MultiblockPartBlockEntity) helper.getLevel().getBlockEntity(tank.parts().getLast());
        helper.assertTrue(first.machine() == tank && last.machine() == tank, "fixture: both belong to the tank");

        double firstCost = nanos(2_000, first::machine);
        double lastCost = nanos(2_000, last::machine);

        Arffornia.LOGGER.info("Server cost: one port call on a tank of {} parts: first part {}, last part {}", tank.parts().size(), shown(firstCost), shown(lastCost));
        helper.assertTrue(lastCost < 4 * firstCost, "the last part costs " + shown(lastCost) + ", the first " + shown(firstCost));
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void moreOfTheFluidInTheAssemblerDoesNotReadTheRecipesAgain(GameTestHelper helper) {
        AssemblerBlockEntity machine = AssemblerGameTests.powered(helper);
        IFluidHandler port = machine.fluidView(SideMode.INPUT);
        FluidStack tar = new FluidStack(ModFluids.WOOD_TAR.get(), 10);

        double intoEmpty = nanos(500, () -> port.fill(tar, IFluidHandler.FluidAction.SIMULATE));
        port.fill(tar, IFluidHandler.FluidAction.EXECUTE);
        double intoSame = nanos(500, () -> port.fill(tar, IFluidHandler.FluidAction.SIMULATE));

        Arffornia.LOGGER.info("Server cost: one fill of the Assembler: empty tank {}, same fluid inside {}", shown(intoEmpty), shown(intoSame));
        helper.assertTrue(intoSame < intoEmpty / 3, "topping up costs " + shown(intoSame) + ", a first fill " + shown(intoEmpty));
        helper.assertTrue(port.fill(new FluidStack(Fluids.WATER, 10), IFluidHandler.FluidAction.SIMULATE) == 0, "and water still stays out");
        helper.succeed();
    }

    private static IItemHandler intake(ServerLevel level, BlockPos port, Direction front) {
        return level.getCapability(Capabilities.ItemHandler.BLOCK, port, front);
    }

    @GameTest(template = "platform_elevator_grown", batch = BATCH)
    public static void aQuayPortFindsItsControllerWithoutLookingThroughTheChunksAgain(GameTestHelper helper) {
        long team = GameTestIds.next();
        var player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.grownSite(helper, player, team, 3);
        elevator.grow(player);
        BlockPos port = elevator.itemPorts().getFirst();
        Direction front = elevator.portFront(port).orElseThrow();
        ServerLevel level = helper.getLevel();
        helper.assertTrue(elevator.level() == 2 && intake(level, port, front) == elevator.intake(), "fixture: a port of the last level answers");

        double scan = nanos(500, () -> SpaceElevatorPartBlock.controllerOf(level, port));
        double lookup = nanos(500, () -> intake(level, port, front));

        Arffornia.LOGGER.info("Server cost: a quay port at the last level: scan of the chunks {}, whole lookup {}", shown(scan), shown(lookup));
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(lookup < scan, "the lookup costs " + shown(lookup) + ", the scan alone " + shown(scan));
        helper.succeed();
    }

    private static SpaceElevatorBlockEntity controllerAt(ServerLevel level, BlockPos at, BlockState controller) {
        level.setBlockAndUpdate(at, controller);
        SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) level.getBlockEntity(at);
        elevator.assumeBuilt(ElevatorPhases.LAST);
        return elevator;
    }

    @GameTest(template = "platform_elevator_grown", batch = BATCH)
    public static void aQuayPortFollowsItsController(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity first = RocketElevatorGameTests.grownSite(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, 1);
        ServerLevel level = helper.getLevel();
        BlockPos at = first.getBlockPos();
        BlockState controller = first.getBlockState();
        BlockPos port = first.itemPorts().getFirst();
        Direction front = first.portFront(port).orElseThrow();
        Direction aside = front.getClockWise();
        level.setBlockAndUpdate(port, SpaceElevatorPartBlock.of(PartLook.PORT));
        helper.assertTrue(intake(level, port, front) == first.intake(), "fixture: the port answers");

        level.removeBlock(at, false);
        level.setBlockAndUpdate(port, SpaceElevatorPartBlock.of(PartLook.PORT));
        helper.assertTrue(intake(level, port, front) == null, "a port whose controller is gone takes nothing");

        SpaceElevatorBlockEntity second = controllerAt(level, at, controller);
        helper.assertTrue(second != first && intake(level, port, front) == second.intake(), "a new controller at the same place answers");

        level.removeBlock(at, false);
        SpaceElevatorBlockEntity third = controllerAt(level, at.relative(aside), controller);
        level.setBlockAndUpdate(port, SpaceElevatorPartBlock.of(PartLook.PORT));
        level.setBlockAndUpdate(port.relative(aside), SpaceElevatorPartBlock.of(PartLook.PORT));
        helper.assertTrue(intake(level, port, front) == null, "the port of the old place is no port of the moved site");
        helper.assertTrue(intake(level, port.relative(aside), front) == third.intake(), "the port of the new place answers");

        level.removeBlock(at.relative(aside), false);
        SpaceElevatorBuildGameTests.forget(helper, first);
        helper.succeed();
    }
}
