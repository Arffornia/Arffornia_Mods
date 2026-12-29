package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlockEntity;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What players see of a formed machine: a change sends only the state, so whoever starts to look at any other moment
 * must get the rest with the chunk. {@link MachineViewer} is the client.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class MachineSyncGameTests {
    private static final String TUNNEL = "platform_tunnel";
    /** The test server ticks as fast as it can, while the chunks around a player who comes load in real time. */
    private static final int CHUNKS_LOAD_TICKS = 200_000;
    private static final int FAR = 400;

    private MachineSyncGameTests() {
    }

    private static TunnelKilnBlockEntity firing(GameTestHelper helper, int segments, int rawIron) {
        TunnelKilnGameTests.registerRecipe(helper.getLevel());
        TunnelKilnBlockEntity kiln = TunnelKilnGameTests.formed(helper, segments);
        TunnelKilnGameTests.feed(kiln, rawIron);
        return kiln;
    }

    /** A kiln that never runs out: how long a chunk takes to arrive does not matter. */
    private static TunnelKilnBlockEntity firingForGood(GameTestHelper helper, int segments) {
        TunnelKilnBlockEntity kiln = firing(helper, segments, 8);
        BlockPos pos = kiln.getBlockPos();
        helper.onEachTick(() -> {
            TunnelKilnGameTests.feed(kilnAt(helper, pos), 1);
            kilnAt(helper, pos).itemView(SideMode.OUTPUT).extractItem(0, 64, false);
        });
        return kiln;
    }

    private static void assertArrived(GameTestHelper helper, MachineViewer viewer) {
        helper.assertTrue(viewer.look() != null, "waiting for the chunk");
    }

    private static TunnelKilnBlockEntity kilnAt(GameTestHelper helper, BlockPos pos) {
        return (TunnelKilnBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static List<Long> ages(TunnelKilnBlockEntity kiln, long elapsed) {
        return kiln.lots().stream().map(lot -> Math.min(lot.time(), lot.age() + elapsed)).toList();
    }

    /** The client moves the lots by itself from the last update, as {@code TunnelKilnRenderer} does. */
    private static void assertSeesKiln(GameTestHelper helper, BlockEntity copy, TunnelKilnBlockEntity kiln) {
        helper.assertTrue(copy instanceof TunnelKilnBlockEntity, "the client should have the kiln, got " + copy);
        TunnelKilnBlockEntity seen = (TunnelKilnBlockEntity) copy;
        helper.assertTrue(seen.parts().equals(kiln.parts()) && seen.segments() == kiln.segments() && seen.original().equals(kiln.original()),
                "the client should know the blocks, got " + seen.parts().size() + " parts and " + seen.segments() + " segments");
        helper.assertTrue(seen.status() == kiln.status(), "the client sees " + seen.status() + ", the kiln is " + kiln.status());
        List<Long> shown = ages(seen, seen.moving() ? helper.getLevel().getGameTime() - seen.syncedAt() : 0);
        List<Long> real = ages(kiln, 0);
        boolean isClose = shown.size() == real.size();
        for (int i = 0; isClose && i < real.size(); i++) {
            isClose = Math.abs(shown.get(i) - real.get(i)) <= 1 && seen.lots().get(i).input().is(kiln.lots().get(i).input().getItem());
        }
        helper.assertTrue(isClose, "the client shows lots at " + shown + ", they are at " + real);
    }

    @GameTest(template = TUNNEL, timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aPlayerWhoWatchesAKilnFromItsFormationSeesEveryLot(GameTestHelper helper) {
        TunnelKilnGameTests.registerRecipe(helper.getLevel());
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 1));
        // something to see arrive before the kiln is there
        helper.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        MachineViewer viewer = new MachineViewer(helper, pos);

        helper.startSequence()
                .thenWaitUntil(() -> assertArrived(helper, viewer))
                .thenExecute(() -> TunnelKilnGameTests.feed(TunnelKilnGameTests.formed(helper, 6), 8))
                .thenIdle(2)
                .thenExecuteFor(300, () -> assertSeesKiln(helper, viewer.look(), kilnAt(helper, pos)))
                .thenExecute(() -> helper.assertTrue(kilnAt(helper, pos).lots().isEmpty() && kilnAt(helper, pos).status() == MachineStatus.IDLE,
                        "fixture: the run should be over, " + kilnAt(helper, pos).lots().size() + " lots left"))
                .thenExecute(viewer::leave)
                .thenSucceed();
    }

    @GameTest(template = TUNNEL, timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aPlayerWhoJoinsMidRunSeesTheLotsWhereTheyAre(GameTestHelper helper) {
        TunnelKilnBlockEntity kiln = firingForGood(helper, 3);
        MachineViewer[] viewer = new MachineViewer[1];

        helper.startSequence()
                .thenIdle(50)
                .thenExecute(() -> viewer[0] = new MachineViewer(helper, kiln.getBlockPos()))
                .thenWaitUntil(() -> assertArrived(helper, viewer[0]))
                .thenExecute(() -> {
                    assertSeesKiln(helper, viewer[0].look(), kiln);
                    viewer[0].leave();
                })
                .thenSucceed();
    }

    @GameTest(template = TUNNEL, timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aPlayerWhoComesBackInRangeSeesWhatHappenedMeanwhile(GameTestHelper helper) {
        TunnelKilnBlockEntity kiln = firingForGood(helper, 3);
        MachineViewer viewer = new MachineViewer(helper, kiln.getBlockPos());

        helper.startSequence()
                .thenWaitUntil(() -> assertArrived(helper, viewer))
                .thenExecute(() -> assertSeesKiln(helper, viewer.look(), kiln))
                .thenExecute(() -> viewer.goTo(kiln.getBlockPos().offset(0, 0, -FAR)))
                .thenWaitUntil(() -> helper.assertTrue(viewer.look() == null, "waiting for the client to drop the chunk"))
                .thenIdle(130)
                .thenExecute(() -> helper.assertTrue(viewer.look() == null, "fixture: the player is still away"))
                .thenExecute(() -> viewer.goTo(kiln.getBlockPos().above(4)))
                .thenWaitUntil(() -> assertArrived(helper, viewer))
                .thenExecute(() -> assertSeesKiln(helper, viewer.look(), kiln))
                .thenExecute(viewer::leave)
                .thenSucceed();
    }

    @GameTest(template = TUNNEL, timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aKilnReadBackFromItsChunkShowsItsLots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TunnelKilnBlockEntity before = firingForGood(helper, 3);
        BlockPos pos = before.getBlockPos();
        MachineViewer[] viewer = new MachineViewer[1];

        helper.startSequence().thenIdle(50).thenExecute(() -> {
            CompoundTag saved = before.saveWithFullMetadata(level.registryAccess());
            level.removeBlockEntity(pos);
            level.setBlockEntity(BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess()));
            helper.assertTrue(kilnAt(helper, pos) != before && kilnAt(helper, pos).lots().size() == before.lots().size(), "fixture: read back with its lots");
            viewer[0] = new MachineViewer(helper, pos);
        }).thenWaitUntil(() -> assertArrived(helper, viewer[0])).thenExecuteFor(80, () -> assertSeesKiln(helper, viewer[0].look(), kilnAt(helper, pos)))
                .thenExecute(() -> viewer[0].leave()).thenSucceed();
    }

    @GameTest(template = TUNNEL, timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aLotEnteringTheLongestTunnelSendsUnderHalfAKilobyte(GameTestHelper helper) {
        TunnelKilnBlockEntity kiln = firingForGood(helper, TunnelKilnBlockEntity.MAX_SEGMENTS);
        MachineViewer viewer = new MachineViewer(helper, kiln.getBlockPos());

        helper.startSequence().thenIdle(150).thenWaitUntil(() -> assertArrived(helper, viewer)).thenExecute(() -> viewer.updateBytes().clear()).thenIdle(50).thenExecute(() -> {
            viewer.look();
            int largest = viewer.updateBytes().stream().mapToInt(Integer::intValue).max().orElse(0);
            helper.assertTrue(kiln.lots().size() == TunnelKilnBlockEntity.MAX_SEGMENTS && viewer.updateBytes().size() >= 5, "fixture: a full tunnel, lots entering");
            helper.assertTrue(largest < 500, "an update should be under 500 bytes, got " + largest);
            assertSeesKiln(helper, viewer.look(), kiln);
            viewer.leave();
        }).thenSucceed();
    }

    /** A locked item waiting behind riding lots used to send one update every tick. */
    @GameTest(template = TUNNEL, timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aLockedItemBehindRidingLotsSendsNothingWhileItWaits(GameTestHelper helper) {
        registerLockedRecipe(helper.getLevel());
        TunnelKilnBlockEntity kiln = firing(helper, 6, 0);
        MachineViewer viewer = new MachineViewer(helper, kiln.getBlockPos());

        helper.startSequence()
                .thenWaitUntil(() -> assertArrived(helper, viewer))
                .thenExecute(() -> TunnelKilnGameTests.feed(kiln, 1))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(kiln.lots().size() == 1, "fixture: one lot rides");
                    kiln.itemView(SideMode.INPUT).insertItem(0, new ItemStack(Items.RAW_COPPER), false);
                    viewer.look();
                    viewer.updateBytes().clear();
                })
                .thenIdle(50)
                .thenExecute(() -> {
                    viewer.look();
                    helper.assertTrue(kiln.lots().size() == 1 && viewer.updateBytes().isEmpty(), "nothing changed in 50 ticks, got " + viewer.updateBytes().size() + " updates");
                })
                .thenWaitUntil(() -> helper.assertTrue(kiln.lots().isEmpty(), "waiting for the lot to leave"))
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(kiln.status() == MachineStatus.LOCKED, "the item is refused once the tunnel is empty, got " + kiln.status());
                    assertSeesKiln(helper, viewer.look(), kiln);
                    viewer.leave();
                })
                .thenSucceed();
    }

    private static void registerLockedRecipe(ServerLevel level) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/tunnel_locked");
        MachineRecipe recipe = new MachineRecipe(MachineTypes.TUNNEL_KILN.id(), Optional.of(Stages.stage(9)),
                List.of(SizedIngredient.of(Items.RAW_COPPER, 1)), List.of(new ItemStack(Items.COPPER_INGOT)), 240, 120);
        List<RecipeHolder<?>> recipes = new ArrayList<>(level.getServer().getRecipeManager().getRecipes());
        recipes.removeIf(holder -> holder.id().equals(id));
        recipes.add(new RecipeHolder<>(id, recipe));
        level.getServer().getRecipeManager().replaceRecipes(recipes);
    }

    @GameTest(template = "platform_tank", timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aPlayerSeesTheLevelOfATankWhileItFillsAndWhenComingLater(GameTestHelper helper) {
        SettlingTankBlockEntity tank = SettlingTankGameTests.largest(helper);
        MachineViewer early = new MachineViewer(helper, tank.getBlockPos());
        MachineViewer[] late = new MachineViewer[1];

        helper.startSequence()
                .thenWaitUntil(() -> assertArrived(helper, early))
                .thenExecute(() -> early.updateBytes().clear())
                .thenExecuteFor(40, () -> tank.fluidView(SideMode.INPUT).fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE))
                .thenIdle(12)
                .thenExecute(() -> {
                    assertSeesTank(helper, early.look(), tank);
                    int largest = early.updateBytes().stream().mapToInt(Integer::intValue).max().orElse(0);
                    helper.assertTrue(largest > 0 && largest < 200, "a level step should be under 200 bytes, got " + largest);
                })
                .thenExecute(() -> late[0] = new MachineViewer(helper, tank.getBlockPos()))
                .thenWaitUntil(() -> assertArrived(helper, late[0]))
                .thenExecute(() -> {
                    assertSeesTank(helper, late[0].look(), tank);
                    late[0].leave();
                    early.leave();
                })
                .thenSucceed();
    }

    private static void assertSeesTank(GameTestHelper helper, BlockEntity copy, SettlingTankBlockEntity tank) {
        helper.assertTrue(copy instanceof SettlingTankBlockEntity seen && seen.parts().equals(tank.parts()) && seen.size().equals(tank.size())
                        && seen.tank().getCapacity() == tank.tank().getCapacity() && FluidStack.matches(seen.tank().getFluid(), tank.tank().getFluid()),
                "the client should see " + tank.tank().getFluidAmount() + " mB, got " + (copy instanceof SettlingTankBlockEntity seen ? seen.tank().getFluidAmount() : copy));
    }

    @GameTest(template = "platform", timeoutTicks = CHUNKS_LOAD_TICKS)
    public static void aPlayerSeesTheAssemblerStartShowItsPartsAndStop(GameTestHelper helper) {
        AssemblerBlockEntity machine = AssemblerGameTests.powered(helper);
        MachineViewer viewer = new MachineViewer(helper, machine.getBlockPos());

        helper.startSequence()
                .thenWaitUntil(() -> assertArrived(helper, viewer))
                .thenExecute(() -> AssemblerGameTests.feedWaxedWire(helper))
                .thenWaitUntil(() -> {
                    AssemblerBlockEntity seen = (AssemblerBlockEntity) viewer.look();
                    helper.assertTrue(machine.working() && seen.working(), "waiting for the client to see it work");
                    helper.assertTrue(seen.parts().equals(machine.parts()) && ItemStack.listMatches(seen.shownInputs(), machine.shownInputs()), "its parts and what is on the line");
                })
                .thenWaitUntil(() -> {
                    AssemblerBlockEntity seen = (AssemblerBlockEntity) viewer.look();
                    helper.assertTrue(!machine.shownOutput().isEmpty() && !machine.working() && !seen.working(), "waiting for the client to see it stop");
                    helper.assertTrue(ItemStack.matches(seen.shownOutput(), machine.shownOutput()) && seen.parts().equals(machine.parts()),
                            "the client shows " + seen.shownOutput() + ", the machine " + machine.shownOutput());
                })
                .thenExecute(viewer::leave)
                .thenSucceed();
    }
}
