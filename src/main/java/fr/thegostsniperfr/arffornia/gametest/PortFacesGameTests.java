package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.compat.create.CreateTestSupport;
import fr.thegostsniperfr.arffornia.compat.create.QuayLine;
import fr.thegostsniperfr.arffornia.compat.mekanism.MekanismTestSupport;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A port placed from now on works by its mouth only, whatever goes through it; one from an older world keeps all its sides. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class PortFacesGameTests {
    private static final String FIELD = "platform_field";
    private static final String BATCH = "port_faces";
    private static final BlockPos CENTRE = new BlockPos(17, 3, 17);

    private PortFacesGameTests() {
    }

    // ---- building --------------------------------------------------------------------------------------------------

    /** A machine built from its own plan, its front to {@code front}, with some blocks changed, formed by {@code player}. */
    private record Built(ServerLevel level, BlockPos trigger, FakePlayer player, Map<PortKind, BlockPos> ports, List<BlockPos> blocks) {
        MultiblockPartBlockEntity part(PortKind kind) {
            return (MultiblockPartBlockEntity) level.getBlockEntity(ports.get(kind));
        }

        MultiblockMachineBlockEntity machine() {
            return (MultiblockMachineBlockEntity) level.getBlockEntity(trigger);
        }

        BlockPos beside(PortKind kind, Direction side) {
            return ports.get(kind).relative(side);
        }

        void wrench(BlockPos pos, Direction face) {
            ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
            wrench.getItem().onItemUseFirst(wrench, new UseOnContext(level, player, InteractionHand.MAIN_HAND, wrench,
                    new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false)));
        }
    }

    private interface Change {
        BlockState of(BlockPlacement planned);
    }

    private static Built build(GameTestHelper helper, Block controller, Direction front, Change change) {
        ServerLevel level = helper.getLevel();
        MultiblockDefinition definition = MultiblockDefinitions.forTrigger(level, controller).orElseThrow();
        BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(32, 9, 32)).forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        BlockPos trigger = helper.absolutePos(CENTRE.above(MultiblockPlan.of(definition).trigger().getY()));
        level.setBlock(trigger, controller.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front), Block.UPDATE_ALL);
        List<BlockPlacement> plan = definition.shape().missing(level, trigger, front);
        Map<PortKind, BlockPos> ports = new EnumMap<>(PortKind.class);
        List<BlockPos> blocks = new ArrayList<>(List.of(trigger));
        for (BlockPlacement planned : plan) {
            BlockState state = change.of(planned);
            level.setBlock(planned.pos(), state, Block.UPDATE_ALL);
            blocks.add(planned.pos());
            if (state.getBlock() instanceof PortBlock port) {
                ports.put(port.kind(), planned.pos());
            }
        }
        return new Built(level, trigger, SettlingTankGameTests.player(helper, GameTestIds.next()), ports, blocks);
    }

    private static Built formed(GameTestHelper helper, Block controller, Direction front, Change change) {
        Built built = build(helper, controller, front, change);
        form(helper, built);
        return built;
    }

    private static void form(GameTestHelper helper, Built built) {
        Multiblocks.Result result = Multiblocks.tryForm(built.level(), built.trigger(), built.player()).orElseThrow();
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The machine should form, got " + result);
    }

    private static Built smelter(GameTestHelper helper) {
        return formed(helper, ModBlocks.SMELTER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
    }

    /** The sides through which anything at all can go in or out. */
    private static Set<Direction> open(ServerLevel level, BlockPos port) {
        Set<Direction> open = EnumSet.noneOf(Direction.class);
        for (Direction side : Direction.values()) {
            if (level.getCapability(Capabilities.ItemHandler.BLOCK, port, side) != null || level.getCapability(Capabilities.EnergyStorage.BLOCK, port, side) != null
                    || level.getCapability(Capabilities.FluidHandler.BLOCK, port, side) != null || MekanismTestSupport.exposesGas(level, port, side)) {
                open.add(side);
            }
        }
        return open;
    }

    private static void assertOpen(GameTestHelper helper, Built built, PortKind kind, Direction... expected) {
        Set<Direction> open = open(built.level(), built.ports().get(kind));
        helper.assertTrue(open.equals(Set.of(expected)), kind + " should be open on " + List.of(expected) + ", is on " + open);
    }

    // ---- the mouth only --------------------------------------------------------------------------------------------

    @GameTest(template = FIELD, batch = BATCH)
    public static void everyPortOfEveryMachineOpensOnOneSideThatLeadsOut(GameTestHelper helper) {
        Set<PortKind> seen = EnumSet.noneOf(PortKind.class);
        for (MultiblockDefinition definition : MultiblockDefinitions.server()) {
            Built built = formed(helper, definition.trigger(), Direction.NORTH, BlockPlacement::state);
            built.ports().forEach((kind, pos) -> {
                Set<Direction> open = open(built.level(), pos);
                helper.assertTrue(open.size() == 1 && !built.blocks().contains(pos.relative(open.iterator().next())), definition.id() + ": " + kind + " is open on " + open);
                seen.add(kind);
            });
        }
        helper.assertTrue(seen.containsAll(EnumSet.complementOf(EnumSet.of(PortKind.GAS_INPUT, PortKind.GAS_OUTPUT))), "Only saw " + seen);
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void aGasPortOpensOnItsMouthOnly(GameTestHelper helper) {
        BlockPos brick = helper.absolutePos(CENTRE.above()).south().east();
        for (PortKind kind : List.of(PortKind.GAS_INPUT, PortKind.GAS_OUTPUT)) {
            Built built = formed(helper, ModBlocks.SMELTER_CONTROLLER.get(), Direction.NORTH,
                    planned -> planned.pos().equals(brick) ? PortBlock.of(kind, Direction.EAST) : planned.state());

            assertOpen(helper, built, kind, Direction.EAST);
        }
        helper.succeed();
    }

    /** The model of a Smelter and of an Assembler draws the ports, so a port turned any way opens where it is drawn. */
    @GameTest(template = FIELD, batch = BATCH)
    public static void thePortsOfAModelledMachineOpenWhereTheModelDrawsThem(GameTestHelper helper) {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (Direction placed : Direction.values()) {
                Change turned = planned -> planned.state().getBlock() instanceof PortBlock port ? PortBlock.of(port.kind(), placed) : planned.state();

                Built smelter = formed(helper, ModBlocks.SMELTER_CONTROLLER.get(), front, turned);
                assertOpen(helper, smelter, PortKind.ITEM_INPUT, Direction.UP);
                assertOpen(helper, smelter, PortKind.FIREBOX, front);
                assertOpen(helper, smelter, PortKind.ITEM_OUTPUT, front.getCounterClockWise());

                Built assembler = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), front, turned);
                assertOpen(helper, assembler, PortKind.ITEM_INPUT, front);
                assertOpen(helper, assembler, PortKind.ITEM_OUTPUT, front);
                assertOpen(helper, assembler, PortKind.FLUID_INPUT, front.getOpposite());
            }
        }
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void aMachineBuiltAsAMirrorImageOpensItsPortsWhereItsModelDrawsThem(GameTestHelper helper) {
        Built built = build(helper, ModBlocks.SMELTER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        BlockPos west = built.ports().get(PortKind.ITEM_OUTPUT);
        BlockPos east = west.east(2);
        built.level().setBlockAndUpdate(west, ModBlocks.MACHINE_CASING.get().defaultBlockState());
        built.level().setBlockAndUpdate(east, PortBlock.of(PortKind.ITEM_OUTPUT, Direction.DOWN));

        form(helper, built);

        helper.assertTrue(built.machine().mirrored() && open(built.level(), east).equals(Set.of(Direction.EAST)), "Open on " + open(built.level(), east));
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void aPortTurnedIntoItsMachineOpensOutOfItOnceFormed(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH,
                planned -> planned.state().is(ModBlocks.ENERGY_INPUT_PORT.get()) ? PortBlock.of(PortKind.ENERGY_INPUT, Direction.WEST) : planned.state());

        assertOpen(helper, built, PortKind.ENERGY_INPUT, Direction.EAST);
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void aPortTheModelDoesNotDrawKeepsTheSideThePlayerGaveIt(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH,
                planned -> planned.state().is(ModBlocks.ENERGY_INPUT_PORT.get()) ? PortBlock.of(PortKind.ENERGY_INPUT, Direction.SOUTH) : planned.state());

        assertOpen(helper, built, PortKind.ENERGY_INPUT, Direction.SOUTH);
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void aPortPlacedByAPlayerWorksByItsMouthOnly(GameTestHelper helper) {
        FakePlayer player = SettlingTankGameTests.player(helper, GameTestIds.next());
        BlockPos pos = helper.absolutePos(CENTRE);
        for (PortKind kind : PortKind.values()) {
            BlockState placed = PortBlock.of(kind).getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(PortBlock.of(kind)),
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));

            helper.assertFalse(placed.getValue(PortBlock.EVERY_SIDE), kind + " is placed as " + placed);
        }
        helper.succeed();
    }

    // ---- the Wrench ------------------------------------------------------------------------------------------------

    @GameTest(template = FIELD, batch = BATCH)
    public static void theWrenchOpensAndClosesOneSideAfterAnother(GameTestHelper helper) {
        Built built = smelter(helper);
        BlockPos port = built.ports().get(PortKind.ITEM_OUTPUT);

        built.wrench(port, Direction.DOWN);
        assertOpen(helper, built, PortKind.ITEM_OUTPUT, Direction.WEST, Direction.DOWN);
        built.wrench(port, Direction.WEST);
        assertOpen(helper, built, PortKind.ITEM_OUTPUT, Direction.DOWN);
        built.wrench(port, Direction.DOWN);
        assertOpen(helper, built, PortKind.ITEM_OUTPUT);
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void theWrenchTurnsAPortThatIsNotFormedYet(GameTestHelper helper) {
        Built built = build(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        BlockPos port = built.ports().get(PortKind.ENERGY_INPUT);
        built.level().setBlockAndUpdate(port, PortBlock.of(PortKind.ENERGY_INPUT, Direction.EAST));

        built.wrench(port, Direction.SOUTH);
        Direction clicked = built.level().getBlockState(port).getValue(PortBlock.FACING);
        built.wrench(port, Direction.SOUTH);
        Direction again = built.level().getBlockState(port).getValue(PortBlock.FACING);

        helper.assertTrue(clicked == Direction.SOUTH && again == Direction.NORTH, "Turned to " + clicked + ", then to " + again);
        helper.succeed();
    }

    // ---- what a player puts against a port ---------------------------------------------------------------------------

    private static void hopper(ServerLevel level, BlockPos pos, Direction towards) {
        level.setBlockAndUpdate(pos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, towards));
    }

    private static void fillOutput(Built built) {
        MultiblockMachineBlockEntity machine = built.machine();
        machine.items().setStackInSlot(machine.type().layout().outputSlot(0), new ItemStack(Items.IRON_INGOT, 4));
    }

    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 100)
    public static void aHopperUnderAnOutputWaitsForTheWrench(GameTestHelper helper) {
        Built built = smelter(helper);
        fillOutput(built);
        BlockPos under = built.beside(PortKind.ITEM_OUTPUT, Direction.DOWN);
        hopper(built.level(), under, Direction.DOWN);
        HopperBlockEntity hopper = (HopperBlockEntity) built.level().getBlockEntity(under);

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(hopper.isEmpty(), "The closed underside gave items");
            built.wrench(built.ports().get(PortKind.ITEM_OUTPUT), Direction.DOWN);
            helper.succeedWhen(() -> helper.assertTrue(hopper.countItem(Items.IRON_INGOT) == 4, "The opened underside gives nothing"));
        });
    }

    /** Under a Smelter one block off the ground nobody can aim at the underside of its output. */
    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 100)
    public static void theWrenchOnAHopperOpensThePortAboveIt(GameTestHelper helper) {
        Built built = smelter(helper);
        fillOutput(built);
        BlockPos under = built.beside(PortKind.ITEM_OUTPUT, Direction.DOWN);
        hopper(built.level(), under, Direction.DOWN);

        built.wrench(under, Direction.WEST);

        assertOpen(helper, built, PortKind.ITEM_OUTPUT, Direction.WEST, Direction.DOWN);
        HopperBlockEntity hopper = (HopperBlockEntity) built.level().getBlockEntity(under);
        helper.succeedWhen(() -> helper.assertTrue(hopper.countItem(Items.IRON_INGOT) == 4, "The hopper takes nothing"));
    }

    /** The line of the first lesson: the Smelter's charcoal feeds a Firebox, and its steel must not get stuck on the way. */
    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 200)
    public static void aHopperIntoAFireboxLeavesTheSteelInTheSmelterAndTakesTheCharcoal(GameTestHelper helper) {
        Built built = smelter(helper);
        BlockPos under = built.beside(PortKind.ITEM_OUTPUT, Direction.DOWN);
        built.level().setBlockAndUpdate(under.west(), ModBlocks.FIREBOX.get().defaultBlockState());
        hopper(built.level(), under, Direction.WEST);
        built.wrench(under, Direction.SOUTH);
        MultiblockMachineBlockEntity machine = built.machine();
        int steel = machine.type().layout().outputSlot(0);
        int charcoal = machine.type().layout().outputSlot(1);
        machine.items().setStackInSlot(steel, new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2));
        machine.items().setStackInSlot(charcoal, new ItemStack(Items.CHARCOAL, 3));

        helper.runAfterDelay(60, () -> {
            HopperBlockEntity hopper = (HopperBlockEntity) built.level().getBlockEntity(under);
            helper.assertTrue(hopper.countItem(Items.CHARCOAL) == 3, "The hopper took " + hopper.countItem(Items.CHARCOAL) + " charcoal of 3");
            helper.assertTrue(machine.items().getStackInSlot(steel).getCount() == 2, "The steel left the Smelter: " + hopper.getItem(0));
            hopper(built.level(), under, Direction.DOWN);
            helper.succeedWhen(() -> helper.assertTrue(machine.items().getStackInSlot(steel).isEmpty(), "A hopper that leads elsewhere takes no steel"));
        });
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void theWrenchOnABlockThatHasItsPortOrPassesByChangesNothing(GameTestHelper helper) {
        Built built = smelter(helper);
        BlockPos beside = built.beside(PortKind.ITEM_OUTPUT, Direction.WEST);
        BlockPos under = built.beside(PortKind.ITEM_OUTPUT, Direction.DOWN);
        hopper(built.level(), beside, Direction.DOWN);
        built.level().setBlockAndUpdate(under, Blocks.CHEST.defaultBlockState());

        built.wrench(beside, Direction.WEST);
        built.wrench(under, Direction.WEST);

        assertOpen(helper, built, PortKind.ITEM_OUTPUT, Direction.WEST);
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 100)
    public static void aHopperFeedsAnInputByItsMouthAndNotByItsSide(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        for (Direction side : List.of(Direction.NORTH, Direction.EAST)) {
            hopper(built.level(), built.beside(PortKind.ITEM_INPUT, side), side.getOpposite());
        }
        HopperBlockEntity ahead = (HopperBlockEntity) built.level().getBlockEntity(built.beside(PortKind.ITEM_INPUT, Direction.NORTH));
        HopperBlockEntity beside = (HopperBlockEntity) built.level().getBlockEntity(built.beside(PortKind.ITEM_INPUT, Direction.EAST));
        ahead.setItem(0, new ItemStack(Items.OAK_PLANKS));
        beside.setItem(0, new ItemStack(Items.OAK_PLANKS));

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(ahead.isEmpty() && !beside.isEmpty(), "At the mouth left: " + ahead.countItem(Items.OAK_PLANKS) + ", at the side: " + beside.countItem(Items.OAK_PLANKS));
            helper.succeed();
        });
    }

    /** Two Create belts and their funnels, as at the quay: what the owner saw going in by the side of an input. */
    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 400)
    public static void aCreateBeltFeedsTheMouthOfAnInput(GameTestHelper helper) {
        belt(helper, Direction.NORTH, true);
    }

    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 400)
    public static void aCreateBeltFeedsNothingIntoTheSideOfAnInput(GameTestHelper helper) {
        belt(helper, Direction.EAST, false);
    }

    private static void belt(GameTestHelper helper, Direction side, boolean isFed) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        QuayLine line = new QuayLine(built.ports().get(PortKind.ITEM_INPUT), side, side.getClockWise());
        line.build(built.level());
        ((ChestBlockEntity) built.level().getBlockEntity(line.chest())).setItem(0, new ItemStack(Items.OAK_PLANKS, 4));
        helper.onEachTick(() -> line.keepTurning(built.level()));
        if (isFed) {
            helper.succeedWhen(() -> helper.assertTrue(planks(built) > 0, "Nothing came in: " + line.describe(built.level())));
        } else {
            helper.runAfterDelay(300, () -> {
                helper.assertTrue(planks(built) == 0, "The closed side let " + planks(built) + " planks in");
                helper.succeed();
            });
        }
    }

    private static int planks(Built built) {
        int count = 0;
        for (int slot = 0; slot < built.machine().items().getSlots(); slot++) {
            ItemStack stack = built.machine().items().getStackInSlot(slot);
            count += stack.is(Items.OAK_PLANKS) ? stack.getCount() : 0;
        }
        return count;
    }

    /** Whether the pipe at {@code pos} draws an arm that touches its neighbour on {@code side}. */
    private static boolean isJoined(ServerLevel level, BlockPos pos, Direction side) {
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        return side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? shape.max(side.getAxis()) > 0.99 : shape.min(side.getAxis()) < 0.01;
    }

    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 100)
    public static void aPipeDrawsAJointWithTheMouthOnlyAndWithASideTheWrenchOpened(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        Direction[] mouths = {Direction.SOUTH, Direction.EAST, Direction.NORTH};
        Direction[] sides = {Direction.WEST, Direction.SOUTH, Direction.EAST};
        List<PortKind> kinds = List.of(PortKind.FLUID_INPUT, PortKind.ENERGY_INPUT, PortKind.ITEM_INPUT);
        List<String> wrong = new ArrayList<>();
        String[] pipes = {"mekanism:basic_mechanical_pipe", "mekanism:basic_universal_cable", "mekanism:basic_logistical_transporter"};
        for (int i = 0; i < kinds.size(); i++) {
            Block pipe = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(pipes[i]));
            built.level().setBlockAndUpdate(built.beside(kinds.get(i), mouths[i]), pipe.defaultBlockState());
            built.level().setBlockAndUpdate(built.beside(kinds.get(i), sides[i]), pipe.defaultBlockState());
        }
        helper.runAfterDelay(20, () -> {
            for (int i = 0; i < kinds.size(); i++) {
                if (!isJoined(built.level(), built.beside(kinds.get(i), mouths[i]), mouths[i].getOpposite())) {
                    wrong.add(pipes[i] + " does not join the mouth");
                }
                if (isJoined(built.level(), built.beside(kinds.get(i), sides[i]), sides[i].getOpposite())) {
                    wrong.add(pipes[i] + " joins a closed side");
                }
                built.wrench(built.ports().get(kinds.get(i)), sides[i]);
            }
        });
        helper.runAfterDelay(40, () -> {
            for (int i = 0; i < kinds.size(); i++) {
                if (!isJoined(built.level(), built.beside(kinds.get(i), sides[i]), sides[i].getOpposite())) {
                    wrong.add(pipes[i] + " does not join a side just opened");
                }
            }
            helper.assertTrue(wrong.isEmpty(), wrong.toString());
            helper.succeed();
        });
    }

    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 100)
    public static void anImmersiveEngineeringPipeDrawsAJointWithTheMouthOnly(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        Block pipe = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        BlockPos ahead = built.beside(PortKind.FLUID_INPUT, Direction.SOUTH);
        BlockPos beside = built.beside(PortKind.FLUID_INPUT, Direction.WEST);
        built.level().setBlockAndUpdate(ahead, pipe.defaultBlockState());
        built.level().setBlockAndUpdate(ahead.south(), pipe.defaultBlockState());
        built.level().setBlockAndUpdate(beside, pipe.defaultBlockState());
        built.level().setBlockAndUpdate(beside.north(), pipe.defaultBlockState());

        helper.runAfterDelay(20, () -> {
            boolean atMouth = isJoined(built.level(), ahead, Direction.NORTH);
            boolean atSide = isJoined(built.level(), beside, Direction.EAST);
            helper.assertTrue(atMouth && !atSide, "Joined at the mouth: " + atMouth + ", at the side: " + atSide);
            helper.succeed();
        });
    }

    /** A pipe needs the mouth; a player with a bucket reaches the port from where they stand. */
    @GameTest(template = FIELD, batch = BATCH)
    public static void aBucketIsPouredFromAnySide(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        BlockPos port = built.ports().get(PortKind.FLUID_INPUT);
        ItemStack bucket = new ItemStack(ModItems.WOOD_TAR_BUCKET.get());
        built.player().setItemInHand(InteractionHand.MAIN_HAND, bucket);

        built.level().getBlockState(port).useItemOn(bucket, built.level(), built.player(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(port), Direction.WEST, port, false));

        helper.assertTrue(built.player().getMainHandItem().is(Items.BUCKET), "The bucket is still " + built.player().getMainHandItem());
        helper.succeed();
    }

    // ---- Create rotation -------------------------------------------------------------------------------------------

    private static Built turnedBy(GameTestHelper helper, BlockState port, Direction motorSide) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, planned -> planned.state().is(ModBlocks.ENERGY_INPUT_PORT.get()) ? port : planned.state());
        BlockPos drive = built.machine().kineticDrives().getFirst();
        built.level().setBlockAndUpdate(drive.relative(motorSide), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor")).defaultBlockState()
                .setValue(BlockStateProperties.FACING, motorSide.getOpposite()));
        CreateTestSupport.setMotorSpeed(built.level(), drive.relative(motorSide), 64);
        return built;
    }

    private static boolean turns(Built built) {
        return ((KineticDrive) built.level().getBlockEntity(built.machine().kineticDrives().getFirst())).turnsFastEnough();
    }

    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 100)
    public static void aShaftTurnsAKineticPortByItsGear(GameTestHelper helper) {
        Built built = turnedBy(helper, CreateTestSupport.kineticPort(Direction.EAST), Direction.EAST);

        helper.succeedWhen(() -> helper.assertTrue(turns(built), "The shaft at the gear should turn the port"));
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void aKineticPortWithItsGearInTheMachineIsTurnedRoundWhenItForms(GameTestHelper helper) {
        Built built = turnedBy(helper, CreateTestSupport.kineticPort(Direction.WEST), Direction.EAST);

        BlockState drive = built.level().getBlockState(built.machine().kineticDrives().getFirst());
        helper.assertTrue(CreateTestSupport.kineticFront(drive) == Direction.EAST, "The gear is on the side of " + drive);
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH, timeoutTicks = 100)
    public static void aShaftBehindAKineticPortTurnsAnOldOneOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block motor = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor"));
        BlockPos fresh = helper.absolutePos(new BlockPos(6, 4, 6));
        BlockPos old = helper.absolutePos(new BlockPos(6, 4, 12));
        level.setBlockAndUpdate(fresh, CreateTestSupport.kineticPort(Direction.EAST));
        level.setBlockAndUpdate(old, CreateTestSupport.kineticPort().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        for (BlockPos port : List.of(fresh, old)) {
            level.setBlockAndUpdate(port.west(), motor.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
            CreateTestSupport.setMotorSpeed(level, port.west(), 64);
        }

        helper.runAfterDelay(20, () -> {
            boolean freshTurns = ((KineticDrive) level.getBlockEntity(fresh)).turnsFastEnough();
            boolean oldTurns = ((KineticDrive) level.getBlockEntity(old)).turnsFastEnough();
            helper.assertTrue(!freshTurns && oldTurns, "New port turns: " + freshTurns + ", old port turns: " + oldTurns);
            helper.succeed();
        });
    }

    // ---- worlds saved before ports had a mouth -----------------------------------------------------------------------

    /** The state of a port as every version before this one saved it. */
    private static CompoundTag oldState(PortKind kind, Direction front) {
        CompoundTag properties = new CompoundTag();
        properties.putString("facing", front.getSerializedName());
        properties.putString("working", "false");
        CompoundTag state = new CompoundTag();
        state.putString("Name", BuiltInRegistries.BLOCK.getKey(PortBlock.of(kind)).toString());
        state.put("Properties", properties);
        return state;
    }

    private static BlockState oldPort(GameTestHelper helper, PortKind kind, Direction front) {
        return NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), oldState(kind, front));
    }

    /** Puts back the block entity an older version saved for a formed port; {@code closed} was switched off with the Wrench. */
    private static void loadOld(GameTestHelper helper, Built built, PortKind kind, Direction closed) {
        ServerLevel level = built.level();
        BlockPos pos = built.ports().get(kind);
        CompoundTag sides = new CompoundTag();
        for (Direction side : Direction.values()) {
            sides.putString(side.getSerializedName(), side == closed ? "none" : kind.sideCycle().getFirst().getSerializedName());
        }
        CompoundTag tag = new CompoundTag();
        tag.put("original", oldState(kind, Direction.NORTH));
        tag.put("master", NbtUtils.writeBlockPos(built.trigger()));
        tag.put("sides", sides);
        MultiblockPartBlockEntity old = new MultiblockPartBlockEntity(pos, level.getBlockState(pos));
        helper.assertTrue(old.getType() == ModBlockEntities.MULTIBLOCK_PART_BE.get(), "The part keeps its block entity type");
        level.removeBlockEntity(pos);
        old.loadWithComponents(tag, level.registryAccess());
        level.setBlockEntity(old);
        level.invalidateCapabilities(pos);
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void aFormedPortFromAnOlderWorldKeepsTheSidesItHad(GameTestHelper helper) {
        for (Block controller : List.of(ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.ASSEMBLER_CONTROLLER.get(), ModBlocks.SETTLING_TANK_CONTROLLER.get())) {
            Built built = formed(helper, controller, Direction.NORTH, BlockPlacement::state);
            for (PortKind kind : built.ports().keySet()) {
                loadOld(helper, built, kind, Direction.EAST);

                assertOpen(helper, built, kind, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST);
                helper.assertTrue(built.part(kind).side(Direction.EAST) == SideMode.NONE, "The side switched off stays off");
            }
        }
        helper.succeed();
    }

    /** The line keeps running even when the player takes the machine apart and forms it again after the update. */
    @GameTest(template = FIELD, batch = BATCH)
    public static void aPortPlacedInAnOlderWorldKeepsAllItsSidesWhenItsMachineFormsAgain(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH,
                planned -> planned.state().getBlock() instanceof PortBlock port ? oldPort(helper, port.kind(), Direction.WEST) : planned.state());
        assertOpen(helper, built, PortKind.ITEM_INPUT, Direction.values());
        BlockPos casing = built.trigger().above();

        built.level().destroyBlock(casing, false);
        built.level().setBlockAndUpdate(casing, ModBlocks.MACHINE_CASING.get().defaultBlockState());
        form(helper, built);

        for (PortKind kind : built.ports().keySet()) {
            assertOpen(helper, built, kind, Direction.values());
        }
        helper.succeed();
    }

    @GameTest(template = FIELD, batch = BATCH)
    public static void anOldPortStillFeedsItsMachineFromItsSide(GameTestHelper helper) {
        Built built = formed(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.NORTH, BlockPlacement::state);
        loadOld(helper, built, PortKind.FLUID_INPUT, Direction.EAST);
        IFluidHandler port = built.level().getCapability(Capabilities.FluidHandler.BLOCK, built.ports().get(PortKind.FLUID_INPUT), Direction.WEST);

        int filled = port.fill(new FluidStack(ModFluids.WOOD_TAR.get(), 1_000), IFluidHandler.FluidAction.EXECUTE);

        helper.assertTrue(filled == 1_000, "Took " + filled + " mB");
        helper.succeed();
    }
}
