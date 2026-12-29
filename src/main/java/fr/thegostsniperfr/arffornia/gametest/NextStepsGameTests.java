package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import fr.thegostsniperfr.arffornia.help.NextSteps;
import fr.thegostsniperfr.arffornia.network.ClientboundNextStepsPacket;
import fr.thegostsniperfr.arffornia.tutorial.TutorialProgress;
import fr.thegostsniperfr.arffornia.tutorial.TutorialState;
import fr.thegostsniperfr.arffornia.progression.TargetNameSync;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** "What now?" answers from what the player carries and what their team works on. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class NextStepsGameTests {
    private NextStepsGameTests() {
    }

    /** A player of a team of their own who asked for the rules instead of the tour. */
    static ServerPlayer withoutTheTour(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        player.getInventory().clearContent();
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) GameTestIds.next());
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withWelcome("rules", 0));
        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
        return player;
    }

    private static NextStep first(ServerPlayer player) {
        return NextSteps.of(player).getFirst();
    }

    private static void assertLeadsTo(GameTestHelper helper, NextStep step, Show show, String arg) {
        helper.assertTrue(step.show() == show && step.arg().equals(arg), "expected " + show + " " + arg + ", got " + step.show() + " " + step.arg());
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aNewcomerIsAnsweredThreeThingsTheTourFirst(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        TutorialUi.request(player, Request.NEXT_STEPS, "");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ClientPackets.sentTo(player, ClientboundNextStepsPacket.class).findAny().isPresent(), "answered"))
                .thenExecute(() -> {
                    List<NextStep> steps = ClientPackets.sentTo(player, ClientboundNextStepsPacket.class).findFirst().orElseThrow().steps();
                    helper.assertTrue(steps.size() == 3, "three things, got " + steps.size());
                    assertLeadsTo(helper, steps.getFirst(), Show.TUTORIAL, "arffornia:new_player");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aHungryPlayerWithoutFoodIsSentToFoodFirst(GameTestHelper helper) {
        ServerPlayer player = withoutTheTour(helper);
        player.getFoodData().setFoodLevel(4);

        NextStep hungry = first(player);
        player.getInventory().add(new ItemStack(Items.APPLE));
        NextStep fed = first(player);

        assertLeadsTo(helper, hungry, Show.RECIPE, "minecraft:bread");
        assertLeadsTo(helper, fed, Show.RECIPE, "arffornia:space_elevator");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void firstStepsAndTheTeamGoalDoNotProposeTheSameElevatorTwice(GameTestHelper helper) {
        ServerPlayer player = withoutTheTour(helper);
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");

        List<NextStep> steps = NextSteps.of(player);

        assertLeadsTo(helper, steps.getFirst(), Show.WORLD, "");
        helper.assertTrue(steps.stream().noneMatch(step -> step.arg().equals("arffornia:space_elevator")), "the tutorial already asks for it");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void theStepThatChoosesTheFirstGoalIsNotSaidAgain(GameTestHelper helper) {
        ServerPlayer player = withoutTheTour(helper);
        GlobalPos site = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 1)));
        PlacedElevators.get(player.server).add(Progressions.activeProgressionOf(player), site);
        PlacedElevators.get(player.server).setPhase(site, 1);
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");

        String step = Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id();
        List<NextStep> steps = NextSteps.of(player);

        PlacedElevators.get(player.server).remove(site);
        leaveServer(player);
        helper.assertTrue(step.equals("target_goal"), "on " + step);
        assertLeadsTo(helper, steps.getFirst(), Show.WORLD, "");
        helper.assertTrue(steps.size() == 3 && steps.stream().noneMatch(said -> said.show() == Show.GOALS), "the goals again: " + steps);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void theAnswerFollowsTheTeamsDeliveryFromTheElevatorToTheLaunch(GameTestHelper helper) {
        ServerPlayer player = withoutTheTour(helper);
        long progressionId = Progressions.activeProgressionOf(player);
        String goalKey = "gametest/next_steps_" + GameTestIds.next();
        ProgressionModel published = ProgressionModels.current(player.server);
        Map<String, ProgressionModel.Rule> withGoal = new HashMap<>(published.milestones());
        withGoal.put(goalKey, new ProgressionModel.Rule(1, List.of(), Map.of("en", "Next steps"), "minecraft:iron_ingot", Map.of("minecraft:iron_ingot", 70), List.of()));
        ProgressionModels.apply(player.server, new ProgressionModel(published.version(), "gametest-next-steps", withGoal));
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));

        assertLeadsTo(helper, first(player), Show.RECIPE, "arffornia:space_elevator");
        player.getInventory().add(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        assertLeadsTo(helper, first(player), Show.GUIDE, "getting-started/rules.md");

        PlacedElevators.get(player.server).add(progressionId, GlobalPos.of(helper.getLevel().dimension(), pos));
        assertLeadsTo(helper, first(player), Show.GOALS, "");

        Progressions.store(player.server, new ProgressionSnapshot(progressionId, Set.of(), null, false, Set.of(), 1, goalKey));
        assertLeadsTo(helper, first(player), Show.RECIPE, "minecraft:iron_ingot");

        GlobalPos here = GlobalPos.of(helper.getLevel().dimension(), pos);
        BlockPos unloaded = pos.offset(0, 0, 20_000);
        PlacedElevators.get(player.server).remove(here);
        PlacedElevators.get(player.server).add(progressionId, GlobalPos.of(helper.getLevel().dimension(), unloaded));
        assertLeadsTo(helper, first(player), Show.PLACE, unloaded.getX() + "," + unloaded.getY() + "," + unloaded.getZ());
        PlacedElevators.get(player.server).remove(GlobalPos.of(helper.getLevel().dimension(), unloaded));
        PlacedElevators.get(player.server).add(progressionId, here);

        player.getInventory().add(new ItemStack(Items.IRON_INGOT, 64));
        player.getInventory().add(new ItemStack(Items.IRON_INGOT, 6));
        assertLeadsTo(helper, first(player), Show.PLACE, pos.getX() + "," + pos.getY() + "," + pos.getZ());
        ProgressionModels.apply(player.server, published);
        PlacedElevators.get(player.server).remove(GlobalPos.of(helper.getLevel().dimension(), pos));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aPlayerOnAPathIsNoLongerOfferedThePaths(GameTestHelper helper) {
        ServerPlayer player = withoutTheTour(helper);
        helper.assertTrue(NextSteps.of(player).stream().anyMatch(step -> step.show() == Show.PATHS), "the paths are offered to who has none");
        TutorialUi.request(player, Request.PATH_CHOICE, "frontier");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(PathMeeting.known(player).isPresent(), "on a path"))
                .thenExecute(() -> {
                    helper.assertTrue(NextSteps.of(player).stream().noneMatch(step -> step.show() == Show.PATHS), "not offered again");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aMissingItemWithSeveralRecipesSaysHowManyWaysItsPageCompares(GameTestHelper helper) {
        ServerPlayer player = withoutTheTour(helper);
        long progressionId = Progressions.activeProgressionOf(player);
        String goalKey = "gametest/next_steps_ways_" + GameTestIds.next();
        ProgressionModel published = ProgressionModels.current(player.server);
        Map<String, ProgressionModel.Rule> withGoal = new HashMap<>(published.milestones());
        withGoal.put(goalKey, new ProgressionModel.Rule(1, List.of(), Map.of("en", "Sheets"), "create:iron_sheet", Map.of("create:iron_sheet", 70), List.of()));
        GlobalPos here = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 1)));
        ProgressionModels.apply(player.server, new ProgressionModel(published.version(), "gametest-next-steps-ways", withGoal));
        PlacedElevators.get(player.server).add(progressionId, here);
        Progressions.store(player.server, new ProgressionSnapshot(progressionId, Set.of(), null, false, Set.of(), 1, goalKey));

        NextStep step = first(player);

        PlacedElevators.get(player.server).remove(here);
        ProgressionModels.apply(player.server, published);
        leaveServer(player);
        helper.assertTrue(step.why().getContents() instanceof TranslatableContents why && why.getKey().endsWith("get_item.why_ways")
                && why.getArgs()[why.getArgs().length - 1].equals(3), "by hand, in the Assembler and in Create's press: " + step.why());
        helper.succeed();
    }

    private static String goalLine(ServerPlayer player) {
        TargetNameSync.send(player);
        return lastGoalLine(player);
    }

    private static String lastGoalLine(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundUpdateTargetNamePacket.class).reduce((before, after) -> after).map(goal -> goal.kind().name()).orElse("nothing sent");
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void theLineLessonStaysOnScreenAfterFirstPowerUntilItIsPutOff(GameTestHelper helper) {
        ServerPlayer newcomer = playerOn(helper);
        ServerPlayer player = playerOn(helper, "tutorial/first_power");

        String before = goalLine(newcomer);
        String due = goalLine(player);
        TutorialUi.request(player, Request.LESSON_LATER, "");
        String putOff = goalLine(player);

        leaveServer(newcomer);
        leaveServer(player);
        helper.assertTrue(!before.equals("LESSON") && due.equals("LESSON") && !putOff.equals("LESSON"), "before First power " + before + ", after " + due + ", put off " + putOff);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void theLineLessonLeavesTheScreenOnceFinishedButNotWhenLeft(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper, "tutorial/first_power");
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        String lesson = TutorialUi.FIRST_LINE.toString();
        TutorialProgress begun = state.progress(lesson).begin(1, "", 1);

        player.setData(ModAttachments.TUTORIALS, state.with(lesson, begun.paused()));
        String left = goalLine(player);
        player.setData(ModAttachments.TUTORIALS, state.with(lesson, begun.completed(1)));
        String finished = goalLine(player);

        leaveServer(player);
        helper.assertTrue(left.equals("LESSON") && !finished.equals("LESSON"), "left " + left + ", finished " + finished);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void theLineLessonLeavesTheScreenWhenSkippedFromTheMenu(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper, "tutorial/first_power");
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        String lesson = TutorialUi.FIRST_LINE.toString();
        player.setData(ModAttachments.TUTORIALS, state.with(lesson, state.progress(lesson).begin(1, "", 1).paused()));
        String left = goalLine(player);

        TutorialUi.request(player, Request.SKIP_TUTORIAL, lesson);
        String skipped = lastGoalLine(player);

        leaveServer(player);
        helper.assertTrue(left.equals("LESSON") && !skipped.equals("LESSON"), "left " + left + ", skipped " + skipped);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theGoalLineAsksForTheModuleOnceTheStageHasItsMilestones(GameTestHelper helper) {
        ServerPlayer player = withoutTheTour(helper);
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        ProgressionBackends.fake().createProgression(team).linkPlayer(player.getUUID(), team).setStage(team, 1, 6, 6, 1, "arffornia:seed_core", 16);
        Progressions.refreshPlayer(player);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(goalLine(player).equals("MODULE"), "the line says " + goalLine(player)))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }
}
