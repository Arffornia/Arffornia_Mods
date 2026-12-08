package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.web.TargetMilestones;
import fr.thegostsniperfr.arffornia.tutorial.TutorialBot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialRegistry;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.status;

/**
 * Previous step and Restart (spec 023, no dead end): in the tour's plot the factory is pasted again and the step gone
 * back to can be done; in the real world nothing is given or completed twice. Also the Wrench: its survival recipe and
 * the tour's graduation gift, granted once.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialRewindGameTests {
    private TutorialRewindGameTests() {
    }

    private static String stepOf(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).map(s -> s.step().id()).orElse("(none)");
    }

    private static boolean inPlot(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false) && TutorialDimension.isIn(player);
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_rewind_back")
    public static void aStepBackInThePlotRebuildsTheFactoryAndTheStepCanBeDoneAgain(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenIdle(70)
                .thenExecute(() -> {
                    Tutorials.goTo(player, "deliver");
                    TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
                    BlockPos pad = session.origin().offset(17, 6, 13);
                    player.getInventory().add(new ItemStack(Items.DIRT, 5));

                    Tutorials.Rewind rewind = Tutorials.previousStep(player);

                    helper.assertTrue(rewind == Tutorials.Rewind.DONE, "went back, got " + rewind);
                    helper.assertTrue("pick_goal".equals(stepOf(player)), "back on pick_goal, got " + stepOf(player));
                    helper.assertTrue(player.serverLevel().getBlockState(pad).is(ModBlocks.SPACE_ELEVATOR.get()),
                            "the earlier step's Space Elevator stands on its pad again");
                    helper.assertTrue(player.getInventory().countItem(Items.DIRT) == 0, "what the plot held is taken back");
                    helper.assertTrue(session.sandboxTarget() == null, "nothing targeted after the rebuild");
                    TargetMilestones.request(player, "tutorial/first_power");
                })
                .thenWaitUntil(() -> helper.assertTrue("deliver".equals(stepOf(player)), "picking the goal again moves on, got " + stepOf(player)))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_rewind_restart")
    public static void aRestartInThePlotGoesBackToTheArrivalAndAStepBackRightAfterWaits(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenIdle(70)
                .thenExecute(() -> {
                    Tutorials.goTo(player, "build_smelter");

                    Tutorials.Rewind restart = Tutorials.restart(player);
                    Tutorials.Rewind again = Tutorials.previousStep(player);

                    helper.assertTrue(restart == Tutorials.Rewind.DONE, "restarted, got " + restart);
                    helper.assertTrue("arrival".equals(stepOf(player)), "on the first step, got " + stepOf(player));
                    helper.assertTrue(again == Tutorials.Rewind.NOTHING_BEFORE, "nothing before the first step, got " + again);
                    helper.assertTrue(status(player, TutorialUi.NEW_PLAYER) == TutorialStatus.IN_PROGRESS, "still running");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void aStepBackInTheWorldGivesNothingAndPassesOverWhatTheWorldShows(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        player.getInventory().add(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        helper.assertTrue("place_elevator".equals(stepOf(player)), "a held Space Elevator passes the craft, got " + stepOf(player));

        Tutorials.Rewind back = Tutorials.previousStep(player);

        helper.assertTrue(back == Tutorials.Rewind.NOTHING_BEFORE, "the craft is already done, got " + back);
        helper.assertTrue("place_elevator".equals(stepOf(player)), "still placing, got " + stepOf(player));
        player.getInventory().clearContent();
        Tutorials.goTo(player, "deliver_goal");

        Tutorials.Rewind toTarget = Tutorials.previousStep(player);
        Tutorials.Rewind tooSoon = Tutorials.restart(player);

        helper.assertTrue(toTarget == Tutorials.Rewind.DONE, "went back, got " + toTarget);
        helper.assertTrue(tooSoon == Tutorials.Rewind.TOO_SOON, "a restart right after a step back waits, got " + tooSoon);
        helper.startSequence()
                .thenIdle(Tutorials.REBUILD_COOLDOWN_TICKS + 1)
                .thenExecute(() -> {
                    Tutorials.Rewind restart = Tutorials.restart(player);

                    helper.assertTrue(restart == Tutorials.Rewind.DONE, "restarted, got " + restart);
                    helper.assertTrue("craft_elevator".equals(stepOf(player)), "a team without an Elevator restarts on the craft, got " + stepOf(player));
                    helper.assertTrue(player.getInventory().isEmpty(), "nothing given");
                    helper.assertTrue(Progressions.find(player.server, team).map(s -> !s.isCompleted("tutorial/first_power")).orElse(false), "not completed");
                    helper.assertTrue(ProgressionEventOutbox.get(player.server).pendingKeys(team).isEmpty(), "nothing for the website");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 3200, batch = "tutorial_rewind_reward")
    public static void aRestartedTourStillGivesItsRewardsOnceAndAReplayGivesNone(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        AtomicReference<TutorialBot.Result> first = new AtomicReference<>();
        AtomicReference<TutorialBot.Result> replay = new AtomicReference<>();
        boolean[] restarted = {false};

        TutorialBot.start(player, TutorialUi.NEW_PLAYER, first::set);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    if (!restarted[0] && "deliver".equals(stepOf(player))) {
                        restarted[0] = Tutorials.restart(player) == Tutorials.Rewind.DONE;
                    }
                    helper.assertTrue(first.get() != null, "the bot is playing");
                })
                .thenExecute(() -> {
                    helper.assertTrue(restarted[0], "the tour was restarted on its delivery");
                    helper.assertTrue(first.get().passed(), "bot failed at " + first.get().step() + ": " + first.get().reason());
                    helper.assertTrue(player.getInventory().countItem(ModItems.WRENCH.get()) == 1, "one graduation Wrench");
                    helper.assertTrue(player.getInventory().countItem(ModItems.CRATE_KEY.get()) == 1, "one crate key");
                    TutorialBot.start(player, TutorialUi.NEW_PLAYER, replay::set);
                })
                .thenWaitUntil(() -> helper.assertTrue(replay.get() != null, "the bot replays"))
                .thenExecute(() -> {
                    helper.assertTrue(replay.get().passed(), "replay failed at " + replay.get().step() + ": " + replay.get().reason());
                    helper.assertTrue(player.getInventory().countItem(ModItems.WRENCH.get()) == 1, "still one Wrench after a replay");
                    helper.assertTrue(player.getInventory().countItem(ModItems.CRATE_KEY.get()) == 1, "still one crate key after a replay");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    /** The tour's factory, where an earlier step loads the Crafter and the next one waits for what it makes. */
    private static TutorialDef echoTour() {
        return TutorialEngineGameTests.register("arffornia_test:rewind_echo_" + GameTestIds.next(), """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Echo"}, "minutes": 1,
                 "space": {"type": "instanced", "template": "arffornia:tutorial/factory_v1", "party_max": 4},
                 "steps": [
                   {"id": "place", "objective": {"en": "Place"}, "complete_when": {"trigger": "place_block", "block": "arffornia:space_elevator"},
                    "solution": [{"type": "place_block", "pos": [17, 6, 13], "block": "arffornia:space_elevator"}]},
                   {"id": "pick", "objective": {"en": "Pick"}, "complete_when": {"trigger": "milestone_targeted", "milestone": "tutorial/first_power"},
                    "solution": [{"type": "target_milestone", "milestone": "tutorial/first_power"}]},
                   {"id": "deliver", "objective": {"en": "Deliver"}, "complete_when": {"trigger": "milestone_delivered", "milestone": "tutorial/first_power"},
                    "solution": [{"type": "deliver_milestone", "milestone": "tutorial/first_power"}]},
                   {"id": "load", "objective": {"en": "Load"}, "complete_when": {"trigger": "confirm"},
                    "solution": [{"type": "insert_item", "pos": [7, 5, 7], "item": "minecraft:oak_planks", "count": 4},
                                 {"type": "insert_item", "pos": [7, 5, 7], "item": "create:shaft", "count": 1},
                                 {"type": "client_report", "trigger": "confirm"}]},
                   {"id": "use", "objective": {"en": "Use"}, "complete_when": {"trigger": "machine_output", "machine": "arffornia:crafter"},
                    "solution": [{"type": "insert_item", "pos": [7, 5, 7], "item": "minecraft:oak_planks", "count": 4},
                                 {"type": "insert_item", "pos": [7, 5, 7], "item": "create:shaft", "count": 1},
                                 {"type": "wait", "seconds": 4}]},
                   {"id": "end", "objective": {"en": "End"}, "complete_when": {"trigger": "confirm"},
                    "solution": [{"type": "client_report", "trigger": "confirm"}]}
                 ]}
                """);
    }

    private static boolean holds(MachineBlockEntity machine, Item item) {
        for (int slot = 0; slot < machine.items().getSlots(); slot++) {
            if (machine.items().getStackInSlot(slot).is(item)) {
                return true;
            }
        }
        return false;
    }

    @GameTest(template = "platform", timeoutTicks = 1200, batch = "tutorial_rewind_echo")
    public static void whatAReplayedMachineMakesAfterAStepBackDoesNotCompleteTheStepUntilThePlayerUsesIt(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        TutorialDef def = echoTour();
        Item waterWheel = BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:water_wheel"));
        Item shaft = BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:shaft"));
        AtomicReference<MachineBlockEntity> crafter = new AtomicReference<>();
        Tutorials.begin(player, def.id(), "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenIdle(70)
                .thenExecute(() -> {
                    Tutorials.goTo(player, "end");
                    TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();

                    Tutorials.Rewind rewind = Tutorials.previousStep(player);

                    helper.assertTrue(rewind == Tutorials.Rewind.DONE, "went back, got " + rewind);
                    helper.assertTrue("use".equals(stepOf(player)), "back on use, got " + stepOf(player));
                    MachineBlockEntity machine = (MachineBlockEntity) session.plot().level().getBlockEntity(session.origin().offset(7, 5, 7));
                    helper.assertTrue(machine != null && machine.replayed(), "the Crafter the replay loaded is marked");
                    crafter.set(machine);
                })
                .thenWaitUntil(() -> helper.assertTrue(holds(crafter.get(), waterWheel), "the replayed craft runs"))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue("use".equals(stepOf(player)), "the replay's craft is no answer, got " + stepOf(player));
                    ItemHandlerHelper.insertItem(crafter.get().items(), new ItemStack(Items.OAK_PLANKS, 4), false);
                    ItemHandlerHelper.insertItem(crafter.get().items(), new ItemStack(shaft), false);
                })
                .thenWaitUntil(() -> helper.assertTrue("end".equals(stepOf(player)), "the player's own craft moves on, got " + stepOf(player)))
                .thenExecute(() -> {
                    TutorialRegistry.remove(Set.of(def.id()));
                    Tutorials.onReload();
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_rewind_leader")
    public static void onlyThePartyLeaderRebuildsTheSharedPlot(GameTestHelper helper) {
        ServerPlayer owner = playerOn(helper);
        ServerPlayer friend = playerOn(helper);
        Tutorials.begin(owner, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(owner), "in the plot"))
                .thenIdle(70)
                .thenExecute(() -> {
                    TutorialSession session = Tutorials.sessionOf(owner.getUUID()).orElseThrow();
                    helper.assertTrue(Tutorials.join(friend, session), "friend joined");
                    Tutorials.goTo(owner, "deliver");
                    owner.getInventory().add(new ItemStack(Items.DIRT, 3));

                    Tutorials.Rewind friendBack = Tutorials.previousStep(friend);
                    Tutorials.Rewind friendRestart = Tutorials.restart(friend);

                    helper.assertTrue(friendBack == Tutorials.Rewind.NOT_LEADER, "a member cannot step back, got " + friendBack);
                    helper.assertTrue(friendRestart == Tutorials.Rewind.NOT_LEADER, "a member cannot restart, got " + friendRestart);
                    helper.assertTrue("deliver".equals(stepOf(owner)), "the plot was not rebuilt, got " + stepOf(owner));
                    helper.assertTrue(owner.getInventory().countItem(Items.DIRT) == 3, "nothing was taken back: no rebuild ran");

                    Tutorials.Rewind ownerBack = Tutorials.previousStep(owner);

                    helper.assertTrue(ownerBack == Tutorials.Rewind.DONE, "the leader steps back, got " + ownerBack);
                    helper.assertTrue("pick_goal".equals(stepOf(friend)), "for everyone, got " + stepOf(friend));
                    leaveServer(owner);
                    helper.assertTrue(session.isLeader(friend), "the member who stays leads when the owner is gone");
                })
                .thenIdle(Tutorials.REBUILD_COOLDOWN_TICKS + 1)
                .thenExecute(() -> {
                    Tutorials.Rewind restart = Tutorials.restart(friend);

                    helper.assertTrue(restart == Tutorials.Rewind.DONE, "the new leader restarts, got " + restart);
                    helper.assertTrue("arrival".equals(stepOf(friend)), "on the first step, got " + stepOf(friend));
                    leaveServer(friend);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform")
    public static void theWrenchIsCraftedFromIronAndCopperAtACraftingTable(GameTestHelper helper) {
        ItemStack i = new ItemStack(Items.IRON_INGOT);
        ItemStack c = new ItemStack(Items.COPPER_INGOT);
        CraftingInput grid = CraftingInput.of(3, 3, NonNullList.of(ItemStack.EMPTY,
                ItemStack.EMPTY, i, ItemStack.EMPTY,
                ItemStack.EMPTY, c, i,
                i, ItemStack.EMPTY, ItemStack.EMPTY));

        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel());

        helper.assertTrue(recipe.isPresent(), "a crafting recipe matches");
        helper.assertTrue(recipe.get().id().equals(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "wrench")), "it is ours, got " + recipe.get().id());
        helper.assertTrue(recipe.get().value().assemble(grid, helper.getLevel().registryAccess()).is(ModItems.WRENCH.get()), "it makes a Wrench");
        helper.succeed();
    }
}
