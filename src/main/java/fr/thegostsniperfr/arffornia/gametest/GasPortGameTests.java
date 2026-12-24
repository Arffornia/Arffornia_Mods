package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.compat.mekanism.MekanismTestSupport;
import fr.thegostsniperfr.arffornia.compat.mekanism.MekanismTestSupport.Gas;
import fr.thegostsniperfr.arffornia.gametest.SettlingTankGameTests.Tank;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/** Spec 035: the gas ports, in a 5x5x5 Settling Tank with one of each beside its controller. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class GasPortGameTests {
    private static final String PLATFORM = "platform_tank";
    private static final long CAPACITY = 4_000;
    private static final Tank TANK = new Tank(5, 5, 5);
    private static final BlockPos INPUT = new BlockPos(2, 3, 1);
    private static final BlockPos OUTPUT = new BlockPos(4, 3, 1);
    private static final Direction FACE = Direction.NORTH;

    private GasPortGameTests() {
    }

    private static Block port(String direction) {
        Block port = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "gas_" + direction + "_port"));
        if (port == Blocks.AIR) {
            throw new IllegalStateException("The gas " + direction + " port should be registered with Mekanism loaded");
        }
        return port;
    }

    private static SettlingTankBlockEntity formed(GameTestHelper helper) {
        return SettlingTankGameTests.formed(helper, TANK, Map.of(INPUT, port("input"), OUTPUT, port("output")));
    }

    private static long insert(GameTestHelper helper, BlockPos port, Gas gas, long amount) {
        return MekanismTestSupport.insert(helper.getLevel(), helper.absolutePos(port), FACE, gas, amount);
    }

    private static long stored(GameTestHelper helper, Gas gas) {
        return MekanismTestSupport.stored(helper.getLevel(), helper.absolutePos(OUTPUT), FACE, gas);
    }

    private static void assertAmount(GameTestHelper helper, String what, long expected, long found) {
        helper.assertTrue(expected == found, what + ": expected " + expected + " mB, got " + found);
    }

    @GameTest(template = PLATFORM)
    public static void aMekanismTankFillsTheMachineThroughTheInputPort(GameTestHelper helper) {
        formed(helper);

        MekanismTestSupport.placeSource(helper.getLevel(), helper.absolutePos(INPUT.relative(FACE)), FACE.getOpposite(), Gas.OXYGEN, 1_500);

        helper.succeedWhen(() -> assertAmount(helper, "Oxygen sent by the Mekanism tank", 1_500, stored(helper, Gas.OXYGEN)));
    }

    @GameTest(template = PLATFORM)
    public static void aSecondGasIsRefusedWhileTheTankIsPartlyFull(GameTestHelper helper) {
        formed(helper);
        assertAmount(helper, "Oxygen accepted", 1_000, insert(helper, INPUT, Gas.OXYGEN, 1_000));

        long hydrogen = insert(helper, INPUT, Gas.HYDROGEN, 500);

        assertAmount(helper, "Hydrogen accepted over oxygen", 0, hydrogen);
        assertAmount(helper, "Oxygen kept", 1_000, stored(helper, Gas.OXYGEN));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theTankStopsAtItsCapacity(GameTestHelper helper) {
        formed(helper);

        long accepted = insert(helper, INPUT, Gas.OXYGEN, 10_000);

        assertAmount(helper, "Oxygen accepted", CAPACITY, accepted);
        assertAmount(helper, "Capacity shown", CAPACITY, MekanismTestSupport.capacity(helper.getLevel(), helper.absolutePos(INPUT), FACE));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aRadioactiveGasIsRefused(GameTestHelper helper) {
        formed(helper);

        assertAmount(helper, "Nuclear waste accepted", 0, insert(helper, INPUT, Gas.NUCLEAR_WASTE, 1_000));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theOutputPortGivesTheGasBackAndNeitherPortWorksBackwards(GameTestHelper helper) {
        formed(helper);
        insert(helper, INPUT, Gas.OXYGEN, 1_000);
        ServerLevel level = helper.getLevel();

        assertAmount(helper, "Oxygen put into the output port", 0, insert(helper, OUTPUT, Gas.OXYGEN, 100));
        assertAmount(helper, "Oxygen taken from the input port", 0, MekanismTestSupport.extract(level, helper.absolutePos(INPUT), FACE, Gas.OXYGEN, 100));
        assertAmount(helper, "Oxygen taken from the output port", 1_000, MekanismTestSupport.extract(level, helper.absolutePos(OUTPUT), FACE, Gas.OXYGEN, 5_000));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aFluidPortDoesNotShowTheGasTank(GameTestHelper helper) {
        formed(helper);

        helper.assertFalse(MekanismTestSupport.exposesGas(helper.getLevel(), helper.absolutePos(TANK.fluidInput()), Direction.SOUTH), "A fluid port must not take gas");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theGasIsStillThereAfterAReload(GameTestHelper helper) {
        SettlingTankBlockEntity tank = formed(helper);
        insert(helper, INPUT, Gas.OXYGEN, 1_234);
        ServerLevel level = helper.getLevel();
        CompoundTag saved = tank.saveWithFullMetadata(level.registryAccess());

        level.removeBlockEntity(tank.getBlockPos());
        SettlingTankBlockEntity loaded = new SettlingTankBlockEntity(tank.getBlockPos(), tank.getBlockState());
        loaded.loadWithComponents(saved, level.registryAccess());
        level.setBlockEntity(loaded);

        assertAmount(helper, "Oxygen after the reload", 1_234, stored(helper, Gas.OXYGEN));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aBrokenPortDropsItselfAndTheMachineComesApart(GameTestHelper helper) {
        formed(helper);
        insert(helper, INPUT, Gas.OXYGEN, 1_000);

        helper.getLevel().destroyBlock(helper.absolutePos(INPUT), true);

        helper.assertItemEntityCountIs(port("input").asItem(), INPUT, 2, 1);
        helper.assertBlockPresent(port("output"), OUTPUT);
        helper.assertBlockPresent(ModBlocks.SETTLING_TANK_CONTROLLER.get(), TANK.controller());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aPortThatWasNeverFormedDropsItself(GameTestHelper helper) {
        helper.setBlock(OUTPUT, port("output"));

        helper.getLevel().destroyBlock(helper.absolutePos(OUTPUT), true);

        helper.assertItemEntityCountIs(port("output").asItem(), OUTPUT, 2, 1);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aHeldContainerEmptiesIntoAPortAndAnEmptyOneFillsFromIt(GameTestHelper helper) {
        FakePlayer player = SettlingTankGameTests.player(helper, GameTestIds.next());
        SettlingTankBlockEntity tank = SettlingTankGameTests.formedBy(helper, TANK, Map.of(INPUT, port("input")), player);
        ItemStack full = MekanismTestSupport.container(Gas.OXYGEN, 500);

        use(helper, player, full);
        long poured = MekanismTestSupport.stored(helper.getLevel(), helper.absolutePos(INPUT), FACE, Gas.OXYGEN);
        ItemStack empty = MekanismTestSupport.container(Gas.OXYGEN, 0);
        use(helper, player, empty);

        assertAmount(helper, "Oxygen poured into the machine", 500, poured);
        assertAmount(helper, "Oxygen left in the first container", 0, MekanismTestSupport.held(full));
        assertAmount(helper, "Oxygen taken back by hand", 500, MekanismTestSupport.held(empty));
        helper.assertFalse(tank.isRemoved(), "The machine stays formed");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void oneContainerOfAStackIsFilled(GameTestHelper helper) {
        FakePlayer player = SettlingTankGameTests.player(helper, GameTestIds.next());
        SettlingTankGameTests.formedBy(helper, TANK, Map.of(INPUT, port("input")), player);
        insert(helper, INPUT, Gas.OXYGEN, 500);
        ItemStack stack = MekanismTestSupport.container(Gas.OXYGEN, 0).copyWithCount(3);

        use(helper, player, stack);

        List<ItemStack> filled = player.getInventory().items.stream().filter(item -> item.is(stack.getItem()) && MekanismTestSupport.held(item) > 0).toList();
        helper.assertTrue(filled.size() == 1 && filled.getFirst().getCount() == 1, "One container of the stack should be filled, got " + filled);
        assertAmount(helper, "Oxygen in the filled container", 500, MekanismTestSupport.held(filled.getFirst()));
        helper.assertTrue(stack.getCount() == 2, "Two empty containers should stay in hand, got " + stack.getCount());
        assertAmount(helper, "Oxygen left in the machine", 0, MekanismTestSupport.stored(helper.getLevel(), helper.absolutePos(INPUT), FACE, Gas.OXYGEN));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aContainerEmptiesByHandIntoAFaceSwitchedOffForPipes(GameTestHelper helper) {
        FakePlayer player = SettlingTankGameTests.player(helper, GameTestIds.next());
        SettlingTankGameTests.formedBy(helper, TANK, Map.of(INPUT, port("input")), player);
        ((MultiblockPartBlockEntity) helper.getBlockEntity(INPUT)).cycleSide(FACE);
        ItemStack full = MekanismTestSupport.container(Gas.OXYGEN, 500);

        use(helper, player, full);

        helper.assertFalse(MekanismTestSupport.exposesGas(helper.getLevel(), helper.absolutePos(INPUT), FACE), "The face is off for pipes");
        assertAmount(helper, "Oxygen left in the container", 0, MekanismTestSupport.held(full));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void gasGoingInMarksTheMachineAsUnsaved(GameTestHelper helper) {
        LevelChunk chunk = helper.getLevel().getChunkAt(formed(helper).getBlockPos());
        chunk.setUnsaved(false);

        insert(helper, INPUT, Gas.OXYGEN, 500);

        helper.assertTrue(chunk.isUnsaved(), "The chunk of the machine should be saved again");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamsContainerTakesNothing(GameTestHelper helper) {
        formed(helper);
        insert(helper, INPUT, Gas.OXYGEN, 1_000);
        ItemStack empty = MekanismTestSupport.container(Gas.OXYGEN, 0);

        use(helper, SettlingTankGameTests.player(helper, GameTestIds.next()), empty);

        assertAmount(helper, "Oxygen taken by a stranger", 0, MekanismTestSupport.held(empty));
        helper.succeed();
    }

    private static void use(GameTestHelper helper, Player player, ItemStack held) {
        BlockPos port = helper.absolutePos(INPUT);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        helper.getLevel().getBlockState(port).useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(port), FACE, port, false));
    }

    @GameTest(template = PLATFORM)
    public static void theAssemblerFormsWithAGasPortForItsFluidPort(GameTestHelper helper) {
        assertForms(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), ModBlocks.FLUID_INPUT_PORT.get(), true);
    }

    @GameTest(template = PLATFORM)
    public static void theInjectorFormsWithAGasPortForItsFluidPort(GameTestHelper helper) {
        assertForms(helper, ModBlocks.INJECTOR_CONTROLLER.get(), ModBlocks.FLUID_INPUT_PORT.get(), true);
    }

    @GameTest(template = PLATFORM)
    public static void theSmelterFormsWithAGasPortForABrickOfItsMiddleLayer(GameTestHelper helper) {
        assertForms(helper, ModBlocks.SMELTER_CONTROLLER.get(), Blocks.BRICKS, false);
    }

    /** Builds the structure from its own plan, puts a gas input port in place of one {@code replaced} block, in the controller's layer for a brick, then forms it. */
    private static void assertForms(GameTestHelper helper, Block controller, Block replaced, boolean losesItsFluid) {
        ServerLevel level = helper.getLevel();
        BlockPos trigger = helper.absolutePos(new BlockPos(6, 3, 6));
        level.setBlock(trigger, controller.defaultBlockState(), Block.UPDATE_ALL);
        MultiblockShape shape = MultiblockDefinitions.forTrigger(level, controller).orElseThrow().shape();
        List<BlockPlacement> plan = shape.missing(level, trigger, Direction.NORTH);
        plan.forEach(block -> level.setBlock(block.pos(), block.state(), Block.UPDATE_ALL));
        BlockPos gasPort = plan.stream().filter(block -> block.state().is(replaced)).map(BlockPlacement::pos)
                .filter(pos -> replaced != Blocks.BRICKS || pos.getY() == trigger.getY()).findFirst().orElseThrow();
        level.setBlock(gasPort, port("input").defaultBlockState(), Block.UPDATE_ALL);

        Multiblocks.Result result = Multiblocks.tryForm(level, trigger, SettlingTankGameTests.player(helper, GameTestIds.next())).orElseThrow();

        helper.assertTrue(result == Multiblocks.Result.FORMED, controller + " should form with a gas port, got " + result);
        helper.assertTrue(MekanismTestSupport.insert(level, gasPort, Direction.UP, Gas.OXYGEN, 100) == 100, "The gas port should take gas");
        MultiblockMachineBlockEntity machine = ((MultiblockPartBlockEntity) level.getBlockEntity(gasPort)).machine();
        helper.assertTrue(machine.lacksFluidInputPort() == losesItsFluid, controller + " should " + (losesItsFluid ? "" : "not ") + "warn that no fluid can go in");
        helper.succeed();
    }
}
