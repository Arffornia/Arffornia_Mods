package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.datagen.TutorialPlotProvider;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket;
import fr.thegostsniperfr.arffornia.tutorial.SandboxMilestones;
import fr.thegostsniperfr.arffornia.tutorial.TutorialBot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialState;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The shipped tutorials of spec 023 (items 7 and 8) on a real server: the tour passes with its solution bot in its
 * real plot, the plot's machines serve the sandbox, {@code first_steps} starts at the team's first undone step, and
 * the field guide shows each tip once, by priority and category.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialContentGameTests {
    private static final ResourceLocation FIELD_GUIDE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "field_guide");

    private TutorialContentGameTests() {
    }

    private static InMemoryProgressionBackend backend() {
        return ProgressionBackends.fake();
    }

    /** A joined survival player on its own progression, where stage 1 with {@code tutorial/first_power} is open. */
    static ServerPlayer playerOn(GameTestHelper helper, String... done) {
        int id = GameTestIds.next();
        MinecraftServer server = helper.getLevel().getServer();
        backend().createProgression(id);
        backend().putModelMilestone("tutorial/first_power", 1);
        ProgressionModels.apply(server, ProgressionModel.of(backend().model(), "content-" + id));
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of(done), 1));
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "content" + id), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setGameMode(GameType.SURVIVAL);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        return player;
    }

    static void leaveServer(ServerPlayer player) {
        Tutorials.leave(player, fr.thegostsniperfr.arffornia.tutorial.TutorialHooks.LeaveReason.LEAVE);
        GameTestPlayers.leave(player);
    }

    static TutorialStatus status(ServerPlayer player, ResourceLocation id) {
        return Tutorials.progress(player, id).status();
    }

    // ------------------------------------------------------------------ the tour

    @GameTest(template = "platform", timeoutTicks = 1600, batch = "tutorial_content")
    public static void theTourPassesWithItsSolutionBotInItsRealPlot(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        AtomicReference<TutorialBot.Result> result = new AtomicReference<>();

        TutorialBot.start(player, TutorialUi.NEW_PLAYER, result::set);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "the bot is playing"))
                .thenExecute(() -> {
                    helper.assertTrue(result.get().passed(), "bot failed at " + result.get().step() + ": " + result.get().reason());
                    helper.assertTrue(!TutorialDimension.isIn(player), "home after the tour");
                    helper.assertTrue(player.getInventory().countItem(ModItems.CRATE_KEY.get()) == 1, "one crate key");
                    helper.assertTrue(player.getInventory().countItem(ModItems.WRENCH.get()) == 1, "the graduation Wrench, given after the inventory came back");
                    helper.assertTrue(Progressions.find(player.server, player.getData(ModAttachments.ACTIVE_PROGRESSION))
                            .map(s -> !s.isCompleted("tutorial/first_power")).orElse(false), "the real progression is untouched (D2)");
                })
                .thenWaitUntil(() -> helper.assertTrue(status(player, TutorialUi.FIRST_STEPS) == TutorialStatus.IN_PROGRESS,
                        "first_steps starts after the tour"))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 800, batch = "tutorial_content")
    public static void theSpaceElevatorInAPlotDeliversToTheSandbox(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long real = player.getData(ModAttachments.ACTIVE_PROGRESSION);

        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false), "in a plot"))
                .thenExecute(() -> {
                    TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
                    helper.assertTrue(Progressions.activeProgressionOf(player) == session.sandboxId(), "the plot's machines serve the sandbox");
                    BlockPos pad = session.origin().offset(17, 6, 13);
                    player.serverLevel().setBlockAndUpdate(pad, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState());
                    SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) player.serverLevel().getBlockEntity(pad);
                    elevator.linkToProgression(Progressions.activeProgressionOf(player));
                    TutorialSandbox.target(player, "tutorial/first_power");
                    SandboxMilestones.Milestone milestone = SandboxMilestones.get("tutorial/first_power").orElseThrow();
                    elevator.setCachedMilestoneDetails(milestone.details("fr_fr"));
                    helper.assertTrue("Première énergie".equals(elevator.getCachedMilestoneDetails().name()), "the title follows the language");
                    for (int slot = 0; slot < milestone.deliver().size(); slot++) {
                        elevator.itemHandler.setStackInSlot(slot, milestone.deliver().get(slot).copy());
                    }

                    MilestoneResult launched = elevator.launch(player);

                    helper.assertTrue(launched == MilestoneResult.COMPLETED, "delivered in the sandbox, got " + launched);
                    helper.assertTrue(session.sandboxDelivered().contains("tutorial/first_power"), "the sandbox has tutorial/first_power");
                    helper.assertTrue(elevator.countItems(milestone.deliver().getFirst().getItem()) == 0, "the items are consumed");
                    helper.assertTrue(Progressions.find(player.server, real).map(s -> !s.isCompleted("tutorial/first_power")).orElse(false),
                            "the real progression is untouched");
                    helper.assertTrue(fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox.get(player.server).pendingKeys(real).isEmpty(), "nothing for the website");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 800, batch = "tutorial_content")
    public static void theTourWorkshopHasACraftingTableAndTheHandCrankIngredientsInTheBarrelBesideIt(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null
                        && player.serverLevel().getBlockState(s.origin().offset(TutorialPlotProvider.WORKSHOP_TABLE)).is(Blocks.CRAFTING_TABLE)).orElse(false),
                        "the plot is pasted"))
                .thenExecute(() -> {
                    TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
                    BarrelBlockEntity barrel = (BarrelBlockEntity) player.serverLevel().getBlockEntity(session.origin().offset(TutorialPlotProvider.WORKSHOP_BARREL));
                    int planks = barrel.countItem(Items.OAK_PLANKS);
                    int alloys = barrel.countItem(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:andesite_alloy")));

                    leaveServer(player);
                    helper.assertTrue(planks == 3 && alloys == 1, "3 planks and 1 andesite alloy in the barrel, got " + planks + " and " + alloys);
                })
                .thenSucceed();
    }

    /** The tour's unlock: the hand crank at the plot's crafting table is locked until the sandbox delivers First power. */
    @GameTest(template = "platform", timeoutTicks = 800, batch = "tutorial_content")
    public static void theTourHandCrankIsLockedAtTheTableUntilTheDeliveryThenCrafts(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Item handCrank = BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:hand_crank"));
        Item alloy = BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:andesite_alloy"));
        List<ItemStack> grid = List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS),
                ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(alloy),
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);

        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null
                        && player.serverLevel().getBlockState(s.origin().offset(TutorialPlotProvider.WORKSHOP_TABLE)).is(Blocks.CRAFTING_TABLE)).orElse(false),
                        "the plot is pasted"))
                .thenExecute(() -> {
                    BlockPos table = Tutorials.sessionOf(player.getUUID()).orElseThrow().origin().offset(TutorialPlotProvider.WORKSHOP_TABLE);
                    ItemStack before = atTable(player, table, grid);
                    MilestoneResult delivered = TutorialSandbox.deliver(player, "tutorial/first_power");
                    ItemStack after = atTable(player, table, grid);

                    leaveServer(player);
                    helper.assertTrue(before.isEmpty(), "no hand crank before the delivery, got " + before);
                    helper.assertTrue(delivered == MilestoneResult.COMPLETED, "the sandbox delivers First power, got " + delivered);
                    helper.assertTrue(after.is(handCrank), "the hand crank is crafted at the plot's table after the delivery, got " + after);
                })
                .thenSucceed();
    }

    private static ItemStack atTable(ServerPlayer player, BlockPos table, List<ItemStack> grid) {
        CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(player.serverLevel(), table));
        for (int slot = 0; slot < grid.size(); slot++) {
            menu.getSlot(1 + slot).set(grid.get(slot).copy());
        }
        return menu.getSlot(0).getItem();
    }

    @GameTest(template = "platform", timeoutTicks = 800, batch = "tutorial_content")
    public static void skippingPickAGoalInTheTourStillTargetsItSoTheDeliveryCanBeDone(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false), "in a plot"))
                .thenExecute(() -> {
                    TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
                    Tutorials.goTo(player, "pick_goal");

                    Tutorials.skipStep(player);

                    helper.assertTrue("tutorial/first_power".equals(session.sandboxTarget()), "the skip set the target, got " + session.sandboxTarget());
                    helper.assertTrue("deliver".equals(session.step().id()), "on to deliver, got " + session.step().id());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void skippingTheDeliveryInTheWorldNeverCompletesTheRealMilestone(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        Tutorials.goTo(player, "deliver_goal");

        Tutorials.skipStep(player);

        helper.assertTrue(status(player, TutorialUi.FIRST_STEPS) == TutorialStatus.COMPLETED, "the last step is skipped");
        helper.assertTrue(Progressions.find(player.server, team).map(s -> !s.isCompleted("tutorial/first_power")).orElse(false), "not completed");
        helper.assertTrue(fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox.get(player.server).pendingKeys(team).isEmpty(), "nothing for the website");
        leaveServer(player);
        helper.succeed();
    }

    // ------------------------------------------------------------------ first steps

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void firstStepsStartsAtTheTeamsFirstUndoneStep(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        GlobalPos elevator = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 1)));
        PlacedElevators.get(player.server).add(team, elevator);
        PlacedElevators.get(player.server).setPhase(elevator, ElevatorPhases.FOUNDATION);

        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");

        TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
        helper.assertTrue("target_goal".equals(session.step().id()), "a team with a built foundation starts at target_goal, got " + session.step().id());
        PlacedElevators.get(player.server).remove(GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 1))));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void firstStepsAsksForTheFoundationWhenTheTeamOnlyPlacedTheKit(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        GlobalPos elevator = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 3)));
        PlacedElevators.get(player.server).add(player.getData(ModAttachments.ACTIVE_PROGRESSION), elevator);

        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");

        TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
        helper.assertTrue("build_foundation".equals(session.step().id()), "a placed kit starts at build_foundation, got " + session.step().id());
        PlacedElevators.get(player.server).remove(elevator);
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void firstStepsIsDoneAtOnceForATeamThatDeliveredFirstPower(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper, "tutorial/first_power");
        PlacedElevators.get(player.server).add(player.getData(ModAttachments.ACTIVE_PROGRESSION),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 2))));

        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");

        helper.assertTrue(status(player, TutorialUi.FIRST_STEPS) == TutorialStatus.COMPLETED, "every step is skipped");
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty(), "no session left");
        PlacedElevators.get(player.server).remove(GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 2))));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 600)
    public static void firstStepsPassesWithItsSolutionBotForANewTeam(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        AtomicReference<TutorialBot.Result> result = new AtomicReference<>();

        TutorialBot.start(player, TutorialUi.FIRST_STEPS, result::set);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "the bot is playing"))
                .thenExecute(() -> {
                    takeDownBotElevator(player);
                    helper.assertTrue(result.get().passed(), "bot failed at " + result.get().step() + ": " + result.get().reason());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    /** The bot's Elevator stands in the shared overworld: take it down without dropping its refund there. */
    private static void takeDownBotElevator(ServerPlayer player) {
        PlacedElevators.get(player.server).first(player.getData(ModAttachments.ACTIVE_PROGRESSION)).ifPresent(at -> {
            ServerLevel level = player.server.getLevel(at.dimension());
            if (level != null && level.getBlockEntity(at.pos()) instanceof SpaceElevatorBlockEntity elevator) {
                elevator.dismantle();
                level.removeBlock(at.pos(), false);
            }
            PlacedElevators.get(player.server).remove(at);
        });
    }

    // ------------------------------------------------------------------ field guide

    private static String tip(String id) {
        return FIELD_GUIDE + "/" + id;
    }

    @GameTest(template = "platform")
    public static void aTipFiresOnceAndGoesToTheLog(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        TriggerBus.fire(player, TriggerEvent.of("team_joined"));
        TriggerBus.fire(player, TriggerEvent.of("team_joined"));

        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        helper.assertTrue(state.tipSeen(tip("team_joined")), "the team tip was shown");
        helper.assertTrue(state.tipsLog().stream().filter(tip("team_joined")::equals).count() == 1, "once in the log, got " + state.tipsLog());
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void theNightTipWaitsForThePlayerToBeOnTheirFirstSteps(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        TriggerBus.fire(player, TriggerEvent.of("night"));
        boolean wasEarly = player.getData(ModAttachments.TUTORIALS).tipSeen(tip("night"));

        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        TriggerBus.fire(player, TriggerEvent.of("night"));
        boolean isSeen = player.getData(ModAttachments.TUTORIALS).tipSeen(tip("night"));

        leaveServer(player);
        helper.assertTrue(!wasEarly, "not on the welcome card or before the tour");
        helper.assertTrue(isSeen, "the night tip was shown");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aNormalTipWaitsTwoMinutesAfterAnotherTipButAHighOneDoesNot(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        TriggerBus.fire(player, TriggerEvent.of("team_joined"));
        TriggerBus.fire(player, TriggerEvent.of("machine_unpowered", Map.of("machine", "arffornia:smelter", "seconds", 20)));
        TriggerBus.fire(player, TriggerEvent.of("item_crafted", Map.of("item", "arffornia:space_elevator")).withAmount(1));

        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        helper.assertTrue(!state.tipSeen(tip("machine_unpowered")), "the normal tip waits");
        helper.assertTrue(state.tipSeen(tip("elevator_item")), "the high tip shows at once");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aCategorySwitchedOffShowsNoTip(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withCategory("builder", false));

        TriggerBus.fire(player, TriggerEvent.of("claim_entered", Map.of("foreign", true)));
        TriggerBus.fire(player, TriggerEvent.of("team_joined"));

        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        helper.assertTrue(!state.tipSeen(tip("claim_entered")), "builder tips are off");
        helper.assertTrue(state.tipSeen(tip("team_joined")), "team tips stay on");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aPlayerWhoKnowsModpacksEndsTheBasicTipsAtOnce(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        TriggerBus.fire(player, TriggerEvent.of("interact_block", Map.of("block", "minecraft:crafting_table")));
        helper.assertTrue(player.getData(ModAttachments.TUTORIALS).tipSeen(tip("recipe_lookup")), "the first basic tip shows");

        TutorialUi.request(player, ServerboundTutorialRequestPacket.Request.TIPS_KNOWN, "basics");
        TriggerBus.fire(player, TriggerEvent.of("player_died", Map.of("damage_type", "minecraft:fall")));
        TriggerBus.fire(player, TriggerEvent.of("team_joined"));

        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        helper.assertTrue(!state.tipSeen(tip("grave")), "no basic tip after that");
        helper.assertTrue(state.tipSeen(tip("team_joined")), "the server's own tips stay on");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void closingThePauseMenuSaysOnceWhereTheSettingsAre(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        Tutorials.clientReport(player, TriggerEvent.of("screen_opened", Map.of("screen", "inventory")));
        boolean wasEarly = player.getData(ModAttachments.TUTORIALS).tipSeen(tip("settings"));
        Tutorials.clientReport(player, TriggerEvent.of("pause_menu_closed"));
        Tutorials.clientReport(player, TriggerEvent.of("pause_menu_closed"));

        boolean isSeen = player.getData(ModAttachments.TUTORIALS).tipSeen(tip("settings"));
        long toasts = ClientPackets.sentTo(player, ClientboundTutorialActionPacket.class).count();
        leaveServer(player);
        helper.assertTrue(!wasEarly, "another screen says nothing about the settings");
        helper.assertTrue(isSeen && toasts == 1, "the settings tip once, seen " + isSeen + ", toasts sent " + toasts);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void theZoomTipWaitsForThePlayerToTravel(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        TriggerBus.fire(player, TriggerEvent.of("biomes_explored", Map.of("value", 1)));
        boolean wasEarly = player.getData(ModAttachments.TUTORIALS).tipSeen(tip("zoom"));
        TriggerBus.fire(player, TriggerEvent.of("biomes_explored", Map.of("value", 2)));
        boolean isSeen = player.getData(ModAttachments.TUTORIALS).tipSeen(tip("zoom"));

        leaveServer(player);
        helper.assertTrue(!wasEarly, "not in the biome the player starts in");
        helper.assertTrue(isSeen, "in the next one");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void onlyAnotherTeamsLandSaysItIsProtected(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        TriggerBus.fire(player, TriggerEvent.of("claim_entered", Map.of("foreign", false, "own", true)));

        helper.assertTrue(!player.getData(ModAttachments.TUTORIALS).tipSeen(tip("claim_entered")), "a player's own land needs no warning");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void theIngredientTipIsOnlyForATeamWithoutASpaceElevator(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        GlobalPos placed = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 3)));
        PlacedElevators.get(player.server).add(player.getData(ModAttachments.ACTIVE_PROGRESSION), placed);

        TriggerBus.fire(player, TriggerEvent.of("item_obtained", Map.of("item", "minecraft:diamond")).withAmount(1));

        helper.assertTrue(!player.getData(ModAttachments.TUTORIALS).tipSeen(tip("elevator_ingredient")), "the team has a Space Elevator");
        PlacedElevators.get(player.server).remove(placed);
        TriggerBus.fire(player, TriggerEvent.of("item_obtained", Map.of("item", "minecraft:diamond")).withAmount(1));
        helper.assertTrue(player.getData(ModAttachments.TUTORIALS).tipSeen(tip("elevator_ingredient")), "now it shows");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void placingAndBreakingASpaceElevatorRecordsItForTheTeam(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        ItemStack stack = new ItemStack(ModBlocks.SPACE_ELEVATOR.get());

        helper.getLevel().setBlockAndUpdate(pos, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState());
        ModBlocks.SPACE_ELEVATOR.get().setPlacedBy(helper.getLevel(), pos, helper.getLevel().getBlockState(pos), player, stack);
        helper.assertTrue(PlacedElevators.get(player.server).has(team), "recorded for the team");

        helper.getLevel().removeBlock(pos, false);
        helper.assertTrue(!PlacedElevators.get(player.server).has(team), "forgotten once broken");
        leaveServer(player);
        helper.succeed();
    }
}
