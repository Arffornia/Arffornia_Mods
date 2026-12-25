package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.multiblock.GuidedBuild;
import fr.thegostsniperfr.arffornia.multiblock.LoadedBlocks;
import net.minecraft.world.level.block.state.BlockState;
import fr.thegostsniperfr.arffornia.multiblock.PlanGrid;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShape;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import fr.thegostsniperfr.arffornia.item.ModItems;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.creative.ModCreativeTabs;
import fr.thegostsniperfr.arffornia.item.GuideBook;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.BuildProgress;
import fr.thegostsniperfr.arffornia.multiblock.BuildStep;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PartChoice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.stream.Stream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The building plan of every shipped structure, and what a player learns from an unformed controller. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class MultiblockPlanGameTests {
    private static final String PLATFORM = "platform_wide";
    /** Its own batch: more tests in the shared one move the Elevator tests, whose neighbours then reach into their platform. */
    private static final String BATCH = "multiblock_plan";
    /** The platform's floor is at y = 1, so a structure one layer below its controller stands on it. */
    private static final BlockPos CONTROLLER = new BlockPos(6, 3, 6);

    private MultiblockPlanGameTests() {
    }

    private static MultiblockDefinition definition(GameTestHelper helper, Block controller) {
        return MultiblockDefinitions.forTrigger(helper.getLevel(), controller).orElseThrow();
    }

    private static Component status(GameTestHelper helper, BlockPos controller) {
        return Multiblocks.status(helper.getLevel(), helper.absolutePos(controller), definition(helper, helper.getBlockState(controller).getBlock()));
    }

    private static void assertStatus(GameTestHelper helper, Component status, String key, Object... counts) {
        TranslatableContents contents = (TranslatableContents) status.getContents();
        List<Object> found = List.of(contents.getArgs());
        helper.assertTrue(contents.getKey().equals("chat.arffornia.multiblock." + key) && found.subList(0, counts.length).equals(List.of(counts)),
                "Expected " + key + " " + List.of(counts) + ", got " + contents.getKey() + " " + found);
    }

    /** Builds the plan around {@link #CONTROLLER} and returns it. */
    private static MultiblockPlan build(GameTestHelper helper, Block controller) {
        MultiblockPlan plan = MultiblockPlan.of(definition(helper, controller));
        plan.blocks().forEach(block -> helper.setBlock(CONTROLLER.offset(block.pos().subtract(plan.trigger())), block.state()));
        return plan;
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void everyShippedPlanFormsWhenBuiltAsDrawn(GameTestHelper helper) {
        List<ResourceLocation> broken = MultiblockDefinitions.server().stream().filter(definition -> !MultiblockPlan.of(definition).forms())
                .map(MultiblockDefinition::id).toList();

        helper.assertTrue(!MultiblockDefinitions.server().isEmpty() && broken.isEmpty(), "Plans that do not form: " + broken);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void smelterPlanCountsItsBlocksControllerFirst(GameTestHelper helper) {
        MultiblockPlan plan = MultiblockPlan.of(definition(helper, ModBlocks.SMELTER_CONTROLLER.get()));

        helper.assertTrue(List.copyOf(plan.counts().keySet()).getFirst() == ModBlocks.SMELTER_CONTROLLER.get()
                        && plan.counts().get(Blocks.BRICKS) == 15 && plan.counts().get(ModBlocks.MACHINE_CASING.get()) == 7,
                "Unexpected block list " + plan.counts());
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void loneCrucibleShowsItsChannelsAndKilns(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.ALLOY_CRUCIBLE.get());

        List<BlockPlacement> missing = definition(helper, ModBlocks.ALLOY_CRUCIBLE.get()).shape()
                .missing(helper.getLevel(), helper.absolutePos(CONTROLLER), Direction.NORTH);

        long kilns = missing.stream().filter(placement -> placement.state().is(ModBlocks.SMELTER_CONTROLLER.get())).count();
        long channels = missing.stream().filter(placement -> placement.state().is(ModBlocks.MOLTEN_CHANNEL.get())).count();
        helper.assertTrue(kilns == 3 && channels == 3, "Expected 3 kilns and 3 channels, got " + kilns + " and " + channels);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void settlingTankPlanPutsItsPortsInTheSides(GameTestHelper helper) {
        MultiblockPlan plan = MultiblockPlan.of(definition(helper, ModBlocks.SETTLING_TANK_CONTROLLER.get()));

        long sidePorts = plan.blocks().stream().filter(block -> block.pos().getY() == 1 && !plan.choice(block).isFixed()
                && !block.state().is(ModBlocks.SETTLING_TANK_CASING.get())).count();
        helper.assertTrue(sidePorts == 3, "Expected the three ports in the side faces, got " + plan.blocks());
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void planNamesWhatMayReplaceABlock(GameTestHelper helper) {
        MultiblockPlan plan = MultiblockPlan.of(definition(helper, ModBlocks.SMELTER_CONTROLLER.get()));

        List<PartChoice> bricks = plan.blocks().stream().filter(block -> block.state().is(Blocks.BRICKS)).filter(block -> block.pos().getY() == 1)
                .map(plan::choice).toList();
        boolean topIsFixed = plan.blocks().stream().filter(block -> block.state().is(Blocks.BRICKS) && block.pos().getY() == 2)
                .allMatch(block -> plan.choice(block).isFixed());
        helper.assertTrue(!bricks.isEmpty() && bricks.stream().allMatch(choice -> choice.accepts(ModBlocks.FLUID_OUTPUT_PORT.get())) && topIsFixed,
                "Only the middle bricks may be a fluid output port, got " + bricks);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void loneControllerSaysHowManyBlocksToPlace(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());

        assertStatus(helper, status(helper, CONTROLLER), "status", 26);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void wrongBlockIsCountedApart(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos corner = CONTROLLER.subtract(plan.trigger());
        helper.setBlock(corner, Blocks.DIRT);
        helper.setBlock(corner.above(2), Blocks.AIR);

        assertStatus(helper, status(helper, CONTROLLER), "status_wrong", 1, 1);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void finishedStructureAsksForTheWrench(GameTestHelper helper) {
        build(helper, ModBlocks.SMELTER_CONTROLLER.get());

        assertStatus(helper, status(helper, CONTROLLER), "ready");
        helper.succeed();
    }

    /** The plate over the machine hides the messages that say the same as it does, and no other. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void onlyTheProgressOfAStructureIsHiddenByItsPlate(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        Component toPlace = status(helper, CONTROLLER);
        build(helper, ModBlocks.SMELTER_CONTROLLER.get());
        Component ready = status(helper, CONTROLLER);

        List<String> hidden = Stream.of("port_side", "sneak_on_formed", "port_count", "incomplete").map(key -> "chat.arffornia.multiblock." + key)
                .filter(key -> Multiblocks.isProgress(Component.translatable(key))).toList();
        helper.assertTrue(Multiblocks.isProgress(toPlace) && Multiblocks.isProgress(ready), "The plate already says " + toPlace + " and " + ready);
        helper.assertTrue(hidden.isEmpty(), "The player would never read " + hidden);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void controllerSetOnTheGroundIsReportedAsBuried(GameTestHelper helper) {
        BlockPos onTheFloor = CONTROLLER.below();
        helper.setBlock(onTheFloor, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos trigger = helper.absolutePos(onTheFloor);

        MultiblockDefinition smelter = definition(helper, ModBlocks.SMELTER_CONTROLLER.get());
        BuildProgress progress = BuildProgress.of(helper.getLevel(), trigger, smelter.shape().missing(helper.getLevel(), trigger, Direction.NORTH),
                MultiblockPlan.of(smelter));

        helper.assertTrue(progress.buried() == 1 && progress.next().stream().allMatch(block -> block.pos().getY() == trigger.getY()),
                "The bottom layer is in the floor, got buried " + progress.buried());
        assertStatus(helper, status(helper, onTheFloor), "status_buried", 1);
        helper.succeed();
    }

    private static Map<Block, Integer> remaining(GameTestHelper helper) {
        BlockPos trigger = helper.absolutePos(CONTROLLER);
        MultiblockDefinition definition = definition(helper, helper.getBlockState(CONTROLLER).getBlock());
        Direction facing = Multiblocks.planFacing(helper.getBlockState(CONTROLLER));
        return BuildProgress.of(helper.getLevel(), trigger, definition.shape().missing(helper.getLevel(), trigger, facing), MultiblockPlan.of(definition)).remaining();
    }

    private static BlockPos planned(MultiblockPlan plan, Block block) {
        BlockPos pos = plan.blocks().stream().filter(placement -> placement.state().is(block)).findFirst().orElseThrow().pos();
        return CONTROLLER.offset(pos.subtract(plan.trigger()));
    }

    private static void assertRemaining(GameTestHelper helper, Map<Block, Integer> expected) {
        Map<Block, Integer> found = remaining(helper);
        helper.assertTrue(found.equals(expected), "Expected " + expected + " to gather, got " + found);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void loneSmelterControllerCountsEveryOtherBlockByType(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());

        assertRemaining(helper, Map.of(Blocks.BRICKS, 15, ModBlocks.MACHINE_CASING.get(), 7, ModBlocks.FIREBOX.get(), 1,
                ModBlocks.ITEM_INPUT_PORT.get(), 1, ModBlocks.ITEM_OUTPUT_PORT.get(), 1, Blocks.MAGMA_BLOCK, 1));
        helper.assertTrue(List.copyOf(remaining(helper).keySet()).subList(0, 2).equals(List.of(Blocks.BRICKS, ModBlocks.MACHINE_CASING.get())),
                "The most numerous come first, got " + remaining(helper));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void loneAssemblerControllerCountsEveryOtherBlockByType(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.ASSEMBLER_CONTROLLER.get());

        assertRemaining(helper, Map.of(ModBlocks.MACHINE_CASING.get(), 25, ModBlocks.ENERGY_INPUT_PORT.get(), 1, ModBlocks.ITEM_INPUT_PORT.get(), 1,
                ModBlocks.ITEM_OUTPUT_PORT.get(), 1, ModBlocks.FLUID_INPUT_PORT.get(), 1));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void halfBuiltSmelterCountsOnlyWhatItsTopLayerLacks(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.SMELTER_CONTROLLER.get());
        plan.blocks().stream().filter(block -> block.pos().getY() == 2)
                .forEach(block -> helper.setBlock(CONTROLLER.offset(block.pos().subtract(plan.trigger())), Blocks.AIR));

        assertRemaining(helper, Map.of(Blocks.BRICKS, 8, ModBlocks.ITEM_INPUT_PORT.get(), 1));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aWrongBlockCountsAsTheOneThePlanAsksFor(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.SMELTER_CONTROLLER.get());
        helper.setBlock(planned(plan, ModBlocks.FIREBOX.get()), Blocks.DIRT);

        assertRemaining(helper, Map.of(ModBlocks.FIREBOX.get(), 1));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aCompletePlanHasNothingLeftToGather(GameTestHelper helper) {
        build(helper, ModBlocks.SMELTER_CONTROLLER.get());

        assertRemaining(helper, Map.of());
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aSubstituteFillsThePlaceOfTheBlockThePlanAsksFor(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.ASSEMBLER_CONTROLLER.get());
        helper.setBlock(planned(plan, ModBlocks.ENERGY_INPUT_PORT.get()), ModBlocks.FIREBOX.get());
        helper.setBlock(planned(plan, ModBlocks.MACHINE_CASING.get()), Blocks.AIR);

        assertRemaining(helper, Map.of(ModBlocks.MACHINE_CASING.get(), 1));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theNextBlockIsInTheBackRowUnlessAPreferredOneFits(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos trigger = helper.absolutePos(CONTROLLER);
        MultiblockDefinition smelter = definition(helper, ModBlocks.SMELTER_CONTROLLER.get());
        BuildProgress progress = BuildProgress.of(helper.getLevel(), trigger, smelter.shape().missing(helper.getLevel(), trigger, Direction.NORTH),
                MultiblockPlan.of(smelter));

        BlockPlacement any = progress.suggestion(Direction.NORTH, List.of(placement -> placement.state().is(Blocks.BRICKS))).orElseThrow();
        BlockPlacement firebox = progress.suggestion(Direction.NORTH, List.of(placement -> placement.state().is(ModBlocks.FIREBOX.get()))).orElseThrow();

        helper.assertTrue(any.pos().getY() == trigger.getY() - 1 && any.pos().getZ() == trigger.getZ() + 2 && firebox.state().is(ModBlocks.FIREBOX.get()),
                "Expected the back of the bottom layer, then the firebox, got " + any + " and " + firebox);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theFirstPreferenceThatFitsWinsOverTheNext(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos trigger = helper.absolutePos(CONTROLLER);
        MultiblockDefinition smelter = definition(helper, ModBlocks.SMELTER_CONTROLLER.get());
        BuildProgress progress = BuildProgress.of(helper.getLevel(), trigger, smelter.shape().missing(helper.getLevel(), trigger, Direction.NORTH),
                MultiblockPlan.of(smelter));

        BlockPlacement suggested = progress.suggestion(Direction.NORTH, List.of(placement -> placement.state().is(ModBlocks.ITEM_OUTPUT_PORT.get()),
                placement -> placement.state().is(ModBlocks.MACHINE_CASING.get()))).orElseThrow();

        helper.assertTrue(suggested.state().is(ModBlocks.ITEM_OUTPUT_PORT.get()), "Expected the held output port before the carried casing, got " + suggested);
        helper.succeed();
    }

    private static BlockPlacement asking(MultiblockPlan plan, Block block) {
        return plan.blocks().stream().filter(placement -> placement.state().is(block)).max(Comparator.comparingInt(placement -> plan.choice(placement).alternatives().size()))
                .orElseThrow();
    }

    /** With no bricks and one tar port in the bag, the player has no bricks; the Assembler's tar recipes stop with a gas port. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aTarOrGasPortIsNotOfferedForTheBlockItReplaces(GameTestHelper helper) {
        MultiblockPlan smelter = MultiblockPlan.of(definition(helper, ModBlocks.SMELTER_CONTROLLER.get()));
        MultiblockPlan assembler = MultiblockPlan.of(definition(helper, ModBlocks.ASSEMBLER_CONTROLLER.get()));
        PartChoice bricks = smelter.choice(asking(smelter, Blocks.BRICKS));
        PartChoice fluid = assembler.choice(asking(assembler, ModBlocks.FLUID_INPUT_PORT.get()));
        PartChoice drive = assembler.choice(asking(assembler, ModBlocks.ENERGY_INPUT_PORT.get()));

        helper.assertTrue(bricks.accepts(ModBlocks.FLUID_OUTPUT_PORT.get()) && !fluid.alternatives().isEmpty(), "The structures must accept what the plate leaves out");
        helper.assertTrue(bricks.candidates(Blocks.BRICKS).equals(List.of(Blocks.BRICKS)) && bricks.offered().lines().isEmpty(),
                "Only bricks go for bricks, got " + bricks.candidates(Blocks.BRICKS));
        helper.assertTrue(fluid.candidates(ModBlocks.FLUID_INPUT_PORT.get()).equals(List.of(ModBlocks.FLUID_INPUT_PORT.get())) && fluid.offered().lines().isEmpty(),
                "No gas port in the place of the fluid input, got " + fluid.candidates(ModBlocks.FLUID_INPUT_PORT.get()));
        helper.assertTrue(drive.candidates(ModBlocks.ENERGY_INPUT_PORT.get()).contains(ModBlocks.FIREBOX.get()), "A firebox replaces the energy port, got " + drive);
        helper.succeed();
    }

    /** The step of a player in front of a lone Smelter controller, who looks at a free place of {@code aimed} while a casing is suggested. */
    private static BuildStep step(GameTestHelper helper, FakePlayer player, Block aimed) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos trigger = helper.absolutePos(CONTROLLER);
        MultiblockDefinition smelter = definition(helper, ModBlocks.SMELTER_CONTROLLER.get());
        MultiblockPlan plan = MultiblockPlan.of(smelter);
        BuildProgress progress = BuildProgress.of(helper.getLevel(), trigger, smelter.shape().missing(helper.getLevel(), trigger, Direction.NORTH), plan);
        Optional<BlockPlacement> looked = progress.next().stream().filter(placement -> placement.state().is(aimed)).findFirst();
        Optional<BlockPlacement> suggested = progress.suggestion(Direction.NORTH, List.of(placement -> placement.state().is(ModBlocks.MACHINE_CASING.get())));
        return BuildStep.of(progress, false, looked, suggested, player.getInventory(),
                placement -> smelter.shape().choice(placement.state(), placement.pos().getY() - trigger.getY()).candidates(placement.state().getBlock())).orElseThrow();
    }

    private static FakePlayer carrier(GameTestHelper helper, Map<Integer, Block> carried) {
        FakePlayer player = reader(helper, new ArrayList<>());
        player.getInventory().selected = 0;
        carried.forEach((slot, block) -> player.getInventory().setItem(slot, new ItemStack(block)));
        return player;
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theStepIsAboutThePlaceThePlayerLooksAt(GameTestHelper helper) {
        FakePlayer player = carrier(helper, Map.of(0, ModBlocks.MACHINE_CASING.get()));

        BuildStep firebox = step(helper, player, ModBlocks.FIREBOX.get());
        BuildStep casing = step(helper, player, ModBlocks.MACHINE_CASING.get());

        helper.assertTrue(firebox.place().orElseThrow().state().is(ModBlocks.FIREBOX.get()) && firebox.action() == BuildStep.Action.GATHER,
                "With casings in hand and the firebox's place in sight, no casing goes there, got " + firebox);
        helper.assertTrue(casing.action() == BuildStep.Action.PLACE, "A casing in hand goes in its own place, got " + casing);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBlockInTheOtherHandIsFound(GameTestHelper helper) {
        FakePlayer player = carrier(helper, Map.of(0, ModBlocks.SMELTER_CONTROLLER.get(), Inventory.SLOT_OFFHAND, ModBlocks.MACHINE_CASING.get()));

        BuildStep step = step(helper, player, ModBlocks.MACHINE_CASING.get());

        helper.assertTrue(step.action() == BuildStep.Action.TAKE && step.slot() == Inventory.SLOT_OFFHAND, "Expected the casing of the other hand, got " + step);
        helper.succeed();
    }

    /** A player who writes down every message; each one is new, since a player gets one answer per cooldown. */
    private static FakePlayer reader(GameTestHelper helper, List<Component> answers) {
        return new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "plan_reader")) {
            @Override
            public void displayClientMessage(Component message, boolean isAboveHotbar) {
                answers.add(message);
            }
        };
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void tooLowAndCompleteAreLeftToTheHologram(GameTestHelper helper) {
        List<Component> answers = new ArrayList<>();
        BlockPos onTheFloor = CONTROLLER.below();
        BlockPos.betweenClosed(onTheFloor.offset(-2, -1, -2), onTheFloor.offset(2, -1, 2)).forEach(pos -> helper.setBlock(pos, Blocks.DIRT));
        helper.setBlock(onTheFloor, ModBlocks.SMELTER_CONTROLLER.get());
        assertStatus(helper, status(helper, onTheFloor), "status_buried", 1);
        Multiblocks.explain(helper.getLevel(), helper.absolutePos(onTheFloor), reader(helper, answers));

        build(helper, ModBlocks.SMELTER_CONTROLLER.get());
        assertStatus(helper, status(helper, CONTROLLER), "ready");
        Multiblocks.explain(helper.getLevel(), helper.absolutePos(CONTROLLER), reader(helper, answers));

        helper.assertTrue(answers.isEmpty(), "Said twice: " + answers);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void multiblockPartsBrokenByHandDropThemselves(GameTestHelper helper) {
        FakePlayer player = reader(helper, new ArrayList<>());
        BlockPos pos = helper.absolutePos(CONTROLLER);
        Stream<Block> parts = BuiltInRegistries.BLOCK.stream().flatMap(block -> MultiblockDefinitions.forTrigger(helper.getLevel(), block).stream())
                .flatMap(definition -> MultiblockPlan.of(definition).accepted().stream())
                .filter(block -> BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Arffornia.MODID));

        List<Block> lost = Stream.concat(parts, Stream.of(ModBlocks.SPACE_ELEVATOR.get())).distinct().filter(block -> {
            BlockState state = block.defaultBlockState();
            return !player.hasCorrectToolForDrops(state, helper.getLevel(), pos)
                    || Block.getDrops(state, helper.getLevel(), pos, null, player, ItemStack.EMPTY).stream().noneMatch(drop -> drop.is(block.asItem()));
        }).toList();

        helper.assertTrue(lost.isEmpty(), "Lost when broken by hand: " + lost);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void controllerAnswersAnEmptyHandOrABlockOfItsPlanAndLetsOthersBePlaced(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        List<Component> answers = new ArrayList<>();
        FakePlayer player = reader(helper, answers);
        BlockPos pos = helper.absolutePos(CONTROLLER);
        player.moveTo(Vec3.atBottomCenterOf(pos.north(3)));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);

        InteractionResult emptyHand = helper.getBlockState(CONTROLLER).useWithoutItem(helper.getLevel(), player, hit);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.MACHINE_CASING.get()));
        InteractionResult withCasing = helper.getBlockState(CONTROLLER).useWithoutItem(helper.getLevel(), player, hit);
        List<InteractionResult> withOthers = Stream.of(Blocks.DIRT, ModBlocks.SMELTER_CONTROLLER.get()).map(block -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block));
            return helper.getBlockState(CONTROLLER).useWithoutItem(helper.getLevel(), player, hit);
        }).toList();

        helper.assertTrue(emptyHand.consumesAction() && withCasing.consumesAction() && withOthers.stream().allMatch(result -> result == InteractionResult.PASS) && answers.size() == 1,
                "Got " + emptyHand + ", " + withCasing + " and " + withOthers + ", answers " + answers);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void controllerLeavesTheClickToAnOffHandWrenchOrBlock(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "off_hand"));
        BlockPos pos = helper.absolutePos(CONTROLLER);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);

        List<InteractionResult> results = Stream.of(ModItems.WRENCH.get(), ModBlocks.MACHINE_CASING.get()).map(held -> {
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(held));
            return helper.getBlockState(CONTROLLER).useWithoutItem(helper.getLevel(), player, hit);
        }).toList();

        helper.assertTrue(results.stream().allMatch(result -> result == InteractionResult.PASS), "Got " + results);
        helper.succeed();
    }

    /** The hint "Hold: place the blocks" asks the same question, so it never shows over a Wrench, which reports or forms. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aWrenchInHandNeverBuilds(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "wrench_hand"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WRENCH.get()));

        boolean takesUse = GuidedBuild.takesUse(helper.getLevel(), helper.absolutePos(CONTROLLER), player);

        helper.assertFalse(takesUse, "A controller used with a Wrench must be left to the Wrench");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void planFacesWhereItsControllerFaces(GameTestHelper helper) {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            BlockState controller = ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState().setValue(ControllerBlock.FACING, front);
            MultiblockShape shape = definition(helper, controller.getBlock()).shape();
            List<BlockPlacement> built = new ArrayList<>(shape.missing(new PlanGrid(List.of(new BlockPlacement(BlockPos.ZERO, controller))),
                    BlockPos.ZERO, Multiblocks.planFacing(controller)));
            built.add(new BlockPlacement(BlockPos.ZERO, controller));

            Direction facing = shape.match(new PlanGrid(built), BlockPos.ZERO).orElseThrow().facing();
            helper.assertTrue(facing == front, "A controller facing " + front + " plans a structure facing " + facing);
        }
        helper.succeed();
    }

    /** Whatever stands beside the controller, even a port where a turned or mirrored Smelter would have it. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBlockPlacedBesideThePlanNeverTurnsIt(GameTestHelper helper) {
        BlockState controller = ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState();
        MultiblockShape shape = definition(helper, controller.getBlock()).shape();
        BlockPlacement trigger = new BlockPlacement(BlockPos.ZERO, controller);
        List<BlockPlacement> plan = shape.missing(new PlanGrid(List.of(trigger)), BlockPos.ZERO, Direction.NORTH);

        List<String> turned = new ArrayList<>();
        for (BlockPos stray : BlockPos.betweenClosed(-3, -1, -3, 3, 1, 3)) {
            for (BlockPlacement part : plan) {
                if (stray.equals(BlockPos.ZERO) || plan.stream().anyMatch(block -> block.pos().equals(stray) && block.state().is(part.state().getBlock()))) {
                    continue;
                }
                List<BlockPlacement> after = shape.missing(new PlanGrid(List.of(trigger, new BlockPlacement(stray.immutable(), part.state()))), BlockPos.ZERO, Direction.NORTH);
                if (!plan.containsAll(after)) {
                    turned.add(part.state().getBlock() + " at " + stray.toShortString());
                }
            }
        }

        helper.assertTrue(turned.isEmpty(), "The plan turned for " + turned.size() + " blocks, such as " + turned.stream().limit(3).toList());
        helper.succeed();
    }

    /** Taking one block off a Smelter built mirrored must not ask to rebuild it the other way. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aMirroredSmelterMissingOneBlockAsksForThatBlockOnly(GameTestHelper helper) {
        BlockState controller = ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState();
        MultiblockShape shape = definition(helper, controller.getBlock()).shape();
        List<BlockPlacement> mirrored = new ArrayList<>(shape.missing(new PlanGrid(List.of(new BlockPlacement(BlockPos.ZERO, controller))), BlockPos.ZERO, Direction.NORTH)
                .stream().map(block -> new BlockPlacement(new BlockPos(-block.pos().getX(), block.pos().getY(), block.pos().getZ()), block.state())).toList());
        BlockPlacement removed = mirrored.stream().filter(block -> block.state().is(Blocks.BRICKS)).findFirst().orElseThrow();
        mirrored.remove(removed);
        mirrored.add(new BlockPlacement(BlockPos.ZERO, controller));

        List<BlockPos> missing = shape.missing(new PlanGrid(mirrored), BlockPos.ZERO, Direction.NORTH).stream().map(BlockPlacement::pos).toList();

        helper.assertTrue(missing.equals(List.of(removed.pos())), "Got " + missing);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void kilnControllerShowsItsFurnacesPlan(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.ALLOY_CRUCIBLE.get());
        BlockPos crucible = helper.absolutePos(CONTROLLER);
        List<BlockPos> kilns = plan.blocks().stream().filter(block -> block.state().is(ModBlocks.SMELTER_CONTROLLER.get()))
                .map(block -> helper.absolutePos(CONTROLLER.offset(block.pos().subtract(plan.trigger())))).toList();

        List<BlockPos> linked = kilns.stream().map(kiln -> Multiblocks.planTrigger(helper.getLevel(), kiln)).toList();
        plan.blocks().stream().filter(block -> block.state().is(ModBlocks.MOLTEN_CHANNEL.get()))
                .forEach(block -> helper.setBlock(CONTROLLER.offset(block.pos().subtract(plan.trigger())), Blocks.AIR));
        List<BlockPos> beforeTheChannels = kilns.stream().map(kiln -> Multiblocks.planTrigger(helper.getLevel(), kiln)).toList();

        List<BlockPos> expected = List.of(crucible, crucible, crucible);
        helper.assertTrue(linked.equals(expected) && beforeTheChannels.equals(expected), "Got " + linked + " and " + beforeTheChannels);
        helper.succeed();
    }

    /** The hologram's label is on the crucible, so the kiln's own click still needs words. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void kilnControllerOfACompleteFurnaceStillAnswers(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.ALLOY_CRUCIBLE.get());
        BlockPos kiln = plan.blocks().stream().filter(block -> block.state().is(ModBlocks.SMELTER_CONTROLLER.get())).findFirst().orElseThrow().pos();
        List<Component> answers = new ArrayList<>();

        Multiblocks.explain(helper.getLevel(), helper.absolutePos(CONTROLLER.offset(kiln.subtract(plan.trigger()))), reader(helper, answers));

        helper.assertTrue(answers.size() == 1, "Got " + answers);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void wrenchOnAKilnControllerNeverFormsTheFurnace(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.ALLOY_CRUCIBLE.get());
        BlockPos kiln = plan.blocks().stream().filter(block -> block.state().is(ModBlocks.SMELTER_CONTROLLER.get())).findFirst().orElseThrow().pos();
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "kiln_wrench"));

        Multiblocks.Result result = Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(CONTROLLER.offset(kiln.subtract(plan.trigger()))), player).orElseThrow();

        helper.assertTrue(result == Multiblocks.Result.INCOMPLETE, "Got " + result);
        helper.assertBlockPresent(ModBlocks.ALLOY_CRUCIBLE.get(), CONTROLLER);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void kilnStartedInFrontOfTheCrucibleIsPartOfThePlan(GameTestHelper helper) {
        BlockPos kiln = CONTROLLER.relative(Direction.NORTH, 2);
        helper.setBlock(CONTROLLER, ModBlocks.ALLOY_CRUCIBLE.get());
        helper.setBlock(kiln, ModBlocks.SMELTER_CONTROLLER.get());

        List<BlockPlacement> missing = definition(helper, ModBlocks.ALLOY_CRUCIBLE.get()).shape()
                .missing(helper.getLevel(), helper.absolutePos(CONTROLLER), Direction.NORTH);

        long kilnsLeft = missing.stream().filter(placement -> placement.state().is(ModBlocks.SMELTER_CONTROLLER.get())).count();
        BlockPos trigger = Multiblocks.planTrigger(helper.getLevel(), helper.absolutePos(kiln));
        helper.assertTrue(kilnsLeft == 2 && trigger.equals(helper.absolutePos(CONTROLLER)), "Kilns left " + kilnsLeft + ", plan at " + trigger);
        helper.succeed();
    }

    /** Asked on an empty grid, so the second kiln has the room a platform does not give. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void secondKilnBesideABuiltOneCompletesTheFurnace(GameTestHelper helper) {
        MultiblockShape shape = definition(helper, ModBlocks.ALLOY_CRUCIBLE.get()).shape();
        BlockPlacement crucible = new BlockPlacement(BlockPos.ZERO, ModBlocks.ALLOY_CRUCIBLE.get().defaultBlockState());
        BlockState controller = ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState();
        List<BlockPlacement> built = new ArrayList<>(List.of(crucible, new BlockPlacement(new BlockPos(0, 0, -2), controller)));
        shape.missing(new PlanGrid(built), BlockPos.ZERO, Direction.NORTH).stream().filter(block -> block.pos().getZ() < 0 && Math.abs(block.pos().getX()) < 2)
                .filter(block -> block.pos().getZ() < -1 || block.pos().getX() == 0).forEach(built::add);
        built.add(new BlockPlacement(new BlockPos(2, 0, 0), controller));

        List<BlockPlacement> missing = shape.missing(new PlanGrid(built), BlockPos.ZERO, Direction.NORTH);
        built.addAll(missing);

        long places = missing.stream().map(BlockPlacement::pos).distinct().count();
        helper.assertTrue(places == missing.size() && shape.match(new PlanGrid(built), BlockPos.ZERO).isPresent(),
                "The plan asks " + missing.size() + " blocks in " + places + " places and does not form");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void floorOfPlanBlocksUnderALoneControllerIsGround(GameTestHelper helper) {
        BlockPos onTheFloor = CONTROLLER.below();
        BlockPos.betweenClosed(onTheFloor.offset(-2, -1, -2), onTheFloor.offset(2, -1, 2)).forEach(pos -> helper.setBlock(pos, Blocks.BRICKS));
        helper.setBlock(onTheFloor, ModBlocks.SMELTER_CONTROLLER.get());

        assertStatus(helper, status(helper, onTheFloor), "status_buried", 1);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void dirtFloorUnderABuiltStructureIsAMistake(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.SMELTER_CONTROLLER.get());
        plan.blocks().stream().filter(block -> block.pos().getY() == 0)
                .forEach(block -> helper.setBlock(CONTROLLER.offset(block.pos().subtract(plan.trigger())), Blocks.DIRT));

        assertStatus(helper, status(helper, CONTROLLER), "status_wrong", 0, 9);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void controllerNearAFinishedFurnaceKeepsItsOwnPlan(GameTestHelper helper) {
        build(helper, ModBlocks.ALLOY_CRUCIBLE.get());
        BlockPos third = Direction.Plane.HORIZONTAL.stream().map(side -> CONTROLLER.relative(side, 2))
                .filter(pos -> !helper.getBlockState(pos).is(ModBlocks.SMELTER_CONTROLLER.get())).findFirst().orElseThrow();
        helper.setBlock(third, ModBlocks.SMELTER_CONTROLLER.get());

        BlockPos trigger = Multiblocks.planTrigger(helper.getLevel(), helper.absolutePos(third));

        helper.assertTrue(trigger.equals(helper.absolutePos(third)), "Got the plan at " + trigger);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void floorOfGlassIsAMistakeNotTheGround(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.SETTLING_TANK_CONTROLLER.get());
        plan.blocks().stream().filter(block -> block.pos().getY() == 0)
                .forEach(block -> helper.setBlock(CONTROLLER.offset(block.pos().subtract(plan.trigger())), Blocks.GLASS));

        assertStatus(helper, status(helper, CONTROLLER), "status_wrong", 0);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void readingAPlanLoadsNoChunk(GameTestHelper helper) {
        BlockPos far = helper.absolutePos(CONTROLLER).offset(5000, 0, 5000);

        boolean isAir = new LoadedBlocks(helper.getLevel()).getBlockState(far).isAir();
        BlockPos trigger = Multiblocks.planTrigger(helper.getLevel(), far);

        helper.assertTrue(isAir && trigger.equals(far) && !helper.getLevel().isLoaded(far), "The chunk at " + far + " was loaded");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void finishedSmelterBesideACrucibleKeepsItsOwnPlan(GameTestHelper helper) {
        MultiblockPlan plan = build(helper, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos front = CONTROLLER.relative(definition(helper, ModBlocks.SMELTER_CONTROLLER.get()).shape()
                .match(new PlanGrid(plan.blocks()), plan.trigger()).orElseThrow().facing(), 2);
        helper.setBlock(front, ModBlocks.ALLOY_CRUCIBLE.get());

        BlockPos trigger = Multiblocks.planTrigger(helper.getLevel(), helper.absolutePos(CONTROLLER));

        helper.assertTrue(trigger.equals(helper.absolutePos(CONTROLLER)), "The finished Smelter follows the plan at " + trigger);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void windowsAreBlocksOfThePlan(GameTestHelper helper) {
        List<Block> without = Stream.of(ModBlocks.SETTLING_TANK_CONTROLLER.get(), ModBlocks.TUNNEL_KILN_ENTRY.get())
                .filter(trigger -> !MultiblockPlan.of(definition(helper, trigger)).accepted().containsAll(List.of(Blocks.GLASS, Blocks.TINTED_GLASS)))
                .map(Block.class::cast).toList();

        helper.assertTrue(without.isEmpty(), "Plans that do not list glass: " + without);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void bookAndCopperMakeTheArfforniaGuide(GameTestHelper helper) {
        if (GuideBook.stack().isEmpty()) {
            helper.succeed();
            return;
        }
        CraftingInput grid = CraftingInput.of(2, 1, List.of(new ItemStack(Items.BOOK), new ItemStack(Items.COPPER_INGOT)));

        ItemStack crafted = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel())
                .map(recipe -> recipe.value().assemble(grid, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);

        helper.assertTrue(ItemStack.isSameItemSameComponents(crafted, GuideBook.stack().get()), "Expected the Arffornia Guide, got " + crafted);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void internalAndRetiredBlocksStayOutOfThePlayersLists(GameTestHelper helper) {
        List<String> hidden = List.of("multiblock_part", "space_elevator_part_block", "crafter_block", "crafter_part_block");
        CreativeModeTab tab = ModCreativeTabs.ARFFORNIA_TAB.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(helper.getLevel().enabledFeatures(), true, helper.getLevel().registryAccess()));

        List<String> visible = hidden.stream().filter(id -> BuiltInRegistries.ITEM.keySet().contains(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, id))
                || tab.getDisplayItems().stream().anyMatch(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals(id))).toList();
        helper.assertTrue(!tab.getDisplayItems().isEmpty() && visible.isEmpty(), "Players can see " + visible);
        helper.succeed();
    }
}
