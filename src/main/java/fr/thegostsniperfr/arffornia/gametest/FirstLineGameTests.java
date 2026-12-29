package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import fr.thegostsniperfr.arffornia.help.NextSteps;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.FirstLine;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PlanGrid;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialBot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.status;

/** The lesson that links a Smelter to an Assembler, in its real plot with the loaded recipes, and the same line at home. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class FirstLineGameTests {
    private static final BlockPos ASSEMBLER = new BlockPos(18, 6, 13);
    private static final BlockPos FIREBOX = new BlockPos(16, 6, 12);
    private static final BlockPos HOPPER = new BlockPos(15, 6, 12);

    private FirstLineGameTests() {
    }

    private static TutorialSession session(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).orElseThrow();
    }

    private static boolean inPlot(ServerPlayer player) {
        return TutorialDimension.isIn(player) && Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false);
    }

    private static void use(ServerPlayer player, ItemStack held, BlockPos relative, Direction face) {
        BlockPos pos = session(player).origin().offset(relative);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, player.serverLevel(), held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)), face, pos, false));
    }

    private static void complete(ServerPlayer player, ResourceLocation id) {
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).with(id.toString(), Tutorials.progress(player, id).begin(1, "", 1).completed(1)));
    }

    /** The bot never fuels the Assembler: only the Smelter's charcoal, through the hopper, can run it. */
    @GameTest(template = "platform", timeoutTicks = 1800, batch = "first_line")
    public static void theLessonsAssemblerRunsOnTheSmeltersCharcoalThenTheLineContinuesAtHome(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        complete(player, TutorialUi.FIRST_STEPS);
        AtomicReference<TutorialBot.Result> result = new AtomicReference<>();
        AtomicBoolean madePlanks = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (inPlot(player) && player.serverLevel().getBlockEntity(session(player).origin().offset(ASSEMBLER)) instanceof MachineBlockEntity machine) {
                for (int slot = 0; slot < machine.items().getSlots(); slot++) {
                    if (machine.items().getStackInSlot(slot).is(ModItems.TARRED_PLANK.get())) {
                        madePlanks.set(true);
                    }
                }
            }
        });

        TutorialBot.start(player, TutorialUi.FIRST_LINE, result::set);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "the bot is playing"))
                .thenExecute(() -> {
                    helper.assertTrue(result.get().passed(), "bot failed at " + result.get().step() + ": " + result.get().reason());
                    helper.assertTrue(madePlanks.get(), "the Assembler made Tarred Planks from the poured tar and the hopper's charcoal");
                    helper.assertTrue(player.getInventory().countItem(ModItems.TARRED_PLANK.get()) == 0, "nothing of the plot comes home");
                })
                .thenWaitUntil(() -> helper.assertTrue(status(player, TutorialUi.FIRST_LINE_HOME) == TutorialStatus.IN_PROGRESS, "the line goes on at home"))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 1800, batch = "first_line")
    public static void theFirstEndOfTheLessonGivesOneMagmaBlockThatWaitsForRoom(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
            player.getInventory().items.set(slot, new ItemStack(Items.DIRT, 64));
        }
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> endLesson(player))
                .thenWaitUntil(() -> helper.assertTrue(!TutorialDimension.isIn(player), "back home"))
                .thenExecute(() -> {
                    int whenFull = player.getInventory().countItem(Items.MAGMA_BLOCK);
                    player.getInventory().items.set(0, ItemStack.EMPTY);
                    LootStash.deliver(player);
                    int withRoom = player.getInventory().countItem(Items.MAGMA_BLOCK);
                    helper.assertTrue(whenFull == 0 && withRoom == 1, "kept while full, then given, got " + whenFull + " then " + withRoom);
                    Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");
                })
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot again"))
                .thenExecute(() -> endLesson(player))
                .thenWaitUntil(() -> helper.assertTrue(!TutorialDimension.isIn(player), "back home again"))
                .thenExecute(() -> {
                    LootStash.deliver(player);
                    helper.assertTrue(player.getInventory().countItem(Items.MAGMA_BLOCK) == 1, "a replay gives none, got " + player.getInventory().countItem(Items.MAGMA_BLOCK));
                    leaveServer(player);
                })
                .thenSucceed();
    }

    private static void endLesson(ServerPlayer player) {
        while (Tutorials.sessionOf(player.getUUID()).filter(session -> session.def().id().equals(TutorialUi.FIRST_LINE)).isPresent()) {
            Tutorials.skipStep(player);
        }
    }

    /** The picture of the machine sheet: built as drawn, both machines form and the charcoal reaches the Firebox. */
    @GameTest(template = "platform", batch = "first_line")
    public static void thePictureOfTheLineShowsALineThatWorks(GameTestHelper helper) {
        FirstLine line = FirstLine.of(MultiblockDefinitions.server()).orElseThrow();
        PlanGrid grid = new PlanGrid(line.plan().blocks());

        BlockState above = grid.getBlockState(FirstLine.HOPPER.above());
        BlockState hopper = grid.getBlockState(FirstLine.HOPPER);

        helper.assertTrue(line.plan().forms(), "the Smelter of the picture does not form");
        helper.assertTrue(new MultiblockPlan(line.assembler(), line.plan().blocks(), FirstLine.ASSEMBLER_CONTROLLER).forms(), "the Assembler of the picture does not form");
        helper.assertTrue(above.is(ModBlocks.ITEM_OUTPUT_PORT.get()) && grid.getBlockState(FirstLine.HOPPER.relative(hopper.getValue(HopperBlock.FACING))).is(ModBlocks.FIREBOX.get()),
                "the hopper links " + above + " to " + grid.getBlockState(FirstLine.HOPPER.relative(hopper.getValue(HopperBlock.FACING))));
        helper.assertTrue(grid.getBlockState(FirstLine.TAR_OUT).is(ModBlocks.FLUID_OUTPUT_PORT.get()) && grid.getBlockState(FirstLine.TAR_IN).is(ModBlocks.FLUID_INPUT_PORT.get()),
                "the tar ports are not where the picture numbers them");
        helper.assertValueEqual(line.plan().blocks().stream().map(BlockPlacement::pos).distinct().count(), (long) line.plan().blocks().size(), "blocks in places of their own");
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "first_line")
    public static void aHopperThatPointsAwayFromTheFireboxIsRefusedAndTheRightOneTaken(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> Tutorials.goTo(player, "hopper"))
                .thenIdle(5)
                .thenExecute(() -> {
                    ServerLevel level = player.serverLevel();
                    BlockPos hopper = session(player).origin().offset(HOPPER);
                    level.setBlockAndUpdate(session(player).origin().offset(FIREBOX), fr.thegostsniperfr.arffornia.block.ModBlocks.FIREBOX.get().defaultBlockState());
                    player.teleportTo(level, hopper.getX() + 0.5, hopper.getY() - 1, hopper.getZ() + 2.5, 180, 0);

                    use(player, new ItemStack(Items.HOPPER), HOPPER.below(), Direction.UP);
                    boolean downwards = level.getBlockState(hopper).is(Blocks.HOPPER);
                    String after = session(player).step().id();
                    use(player, new ItemStack(Items.HOPPER), FIREBOX, Direction.WEST);

                    helper.assertTrue(!downwards && "hopper".equals(after), "a hopper pointing down is refused, step " + after);
                    helper.assertTrue(level.getBlockState(hopper).is(Blocks.HOPPER) && level.getBlockState(hopper).getValue(HopperBlock.FACING) == Direction.EAST,
                            "a hopper pointing at the Firebox stands, got " + level.getBlockState(hopper));
                    helper.assertTrue("form_assembler".equals(session(player).step().id()), "and ends the step, got " + session(player).step().id());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "first_line")
    public static void theHoppersStepWaitsForTheWrenchNotForAnEmptyHand(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    while (!"open_port".equals(session(player).step().id())) {
                        Tutorials.skipStep(player);
                    }
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    BlockPos hopper = session(player).origin().offset(HOPPER);
                    player.teleportTo(player.serverLevel(), hopper.getX() + 0.5, hopper.getY() - 1, hopper.getZ() + 2.5, 180, 0);

                    use(player, ItemStack.EMPTY, HOPPER, Direction.SOUTH);
                    player.closeContainer();
                    String afterHand = session(player).step().id();
                    use(player, new ItemStack(ModItems.WRENCH.get()), HOPPER, Direction.SOUTH);

                    helper.assertTrue("open_port".equals(afterHand), "looking into the hopper opens nothing, got " + afterHand);
                    helper.assertTrue("flow".equals(session(player).step().id()), "the Wrench opens the port, got " + session(player).step().id());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "first_line")
    public static void thePlaceTheHoppersStepNamesIsFreeAndSeesTheHopperThatTheAssemblerHides(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    while (!"open_port".equals(session(player).step().id())) {
                        Tutorials.skipStep(player);
                    }
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    ServerLevel level = player.serverLevel();
                    BlockPos origin = session(player).origin();
                    var named = session(player).step().onEnter().stream().filter(action -> "highlight".equals(action.type()))
                            .map(action -> action.args().getAsJsonObject("target")).filter(target -> target.has("stand")).findFirst().orElseThrow().getAsJsonArray("stand");
                    BlockPos stand = origin.offset(named.get(0).getAsInt(), named.get(1).getAsInt(), named.get(2).getAsInt());

                    boolean isFree = level.getBlockState(stand).isAir() && level.getBlockState(stand.above()).isAir()
                            && !level.getBlockState(stand.below()).getCollisionShape(level, stand.below()).isEmpty();
                    boolean seenFromThere = seesHopper(player, stand);
                    boolean seenFromTheAssembler = seesHopper(player, origin.offset(ASSEMBLER.getX(), stand.getY() - origin.getY(), ASSEMBLER.getZ() + 1));

                    helper.assertTrue(isFree, "a player can stand at " + stand);
                    helper.assertTrue(seenFromThere && !seenFromTheAssembler,
                            "the hopper is seen from the named place only, got " + seenFromThere + " there and " + seenFromTheAssembler + " before the Assembler");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    private static boolean seesHopper(ServerPlayer player, BlockPos feet) {
        BlockPos hopper = session(player).origin().offset(HOPPER);
        Vec3 eye = feet.getBottomCenter().add(0, 1.62, 0);
        var hit = player.level().clip(new ClipContext(eye, hopper.getCenter(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(hopper);
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "first_line")
    public static void tarCannotBePouredOnTheDeckOfAPlot(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    ItemStack tar = new ItemStack(ModItems.WOOD_TAR_BUCKET.get());
                    player.setItemInHand(InteractionHand.MAIN_HAND, tar);
                    player.setXRot(90);

                    player.gameMode.useItem(player, player.serverLevel(), tar, InteractionHand.MAIN_HAND);

                    helper.assertTrue(player.getMainHandItem().is(ModItems.WOOD_TAR_BUCKET.get()), "the bucket stays full, got " + player.getMainHandItem());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200, batch = "first_line")
    public static void theLineAtHomeWaitsForTheFirstStepsToEnd(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        complete(player, TutorialUi.FIRST_LINE);
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        TutorialStatus during = status(player, TutorialUi.FIRST_LINE_HOME);

        while (Tutorials.sessionOf(player.getUUID()).isPresent()) {
            Tutorials.skipStep(player);
        }

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(status(player, TutorialUi.FIRST_LINE_HOME) == TutorialStatus.IN_PROGRESS, "it starts once they are done"))
                .thenExecute(() -> {
                    helper.assertTrue(during == TutorialStatus.NOT_STARTED, "not over the first steps, got " + during);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "first_line")
    public static void theFirstPartClosesTheMachineSoThatTheNextStepStartsInTheWorld(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> Tutorials.goTo(player, "first_part"))
                .thenIdle(5)
                .thenExecute(() -> {
                    player.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.threeRows(id, inventory), Component.empty()));
                    helper.assertTrue(player.containerMenu != player.inventoryMenu, "a screen is open");
                    player.getInventory().add(new ItemStack(ModItems.TARRED_PLANK.get()));
                })
                .thenWaitUntil(() -> helper.assertTrue("sheet".equals(session(player).step().id()), "the part ends the step"))
                .thenExecute(() -> {
                    helper.assertTrue(player.containerMenu == player.inventoryMenu, "the screen is closed");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    /** At home only the results count: any fuel, pipe or place will do. */
    @GameTest(template = "platform", timeoutTicks = 100, batch = "first_line")
    public static void theLineAtHomeIsDoneWhateverTheWayItIsBuilt(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long progression = Progressions.activeProgressionOf(player);
        Tutorials.begin(player, TutorialUi.FIRST_LINE_HOME, "test");

        TriggerBus.fireForProgression(player.server, progression, TriggerEvent.of("machine_output", Map.of("machine", "arffornia:smelter")));
        String second = session(player).step().id();
        TriggerBus.fireForProgression(player.server, progression, TriggerEvent.of("machine_output", Map.of("machine", "arffornia:assembler")));

        helper.assertTrue("assembler".equals(second), "the Smelter's output ends the first step, got " + second);
        helper.assertTrue(status(player, TutorialUi.FIRST_LINE_HOME) == TutorialStatus.COMPLETED, "the Assembler's output ends the tutorial");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100, batch = "first_line")
    public static void whatNowProposesTheLessonOnceFirstPowerIsDeliveredAndNoMoreWithAPlankInHand(GameTestHelper helper) {
        ServerPlayer newcomer = playerOn(helper);
        ServerPlayer player = playerOn(helper, "tutorial/first_power");

        boolean before = proposed(newcomer);
        boolean after = proposed(player);
        player.getInventory().add(new ItemStack(ModItems.TARRED_PLANK.get()));
        boolean withPlank = proposed(player);

        leaveServer(newcomer);
        leaveServer(player);
        helper.assertTrue(!before && after && !withPlank, "before First power " + before + ", after " + after + ", with a plank " + withPlank);
        helper.succeed();
    }

    private static boolean proposed(ServerPlayer player) {
        List<NextStep> steps = NextSteps.of(player);
        return steps.stream().anyMatch(step -> step.show() == Show.TUTORIAL && step.arg().equals(TutorialUi.FIRST_LINE.toString()));
    }
}
