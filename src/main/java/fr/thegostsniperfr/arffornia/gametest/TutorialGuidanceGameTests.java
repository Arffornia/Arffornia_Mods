package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorGoals;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.web.TargetMilestones;
import fr.thegostsniperfr.arffornia.rocket.ClearShot;
import fr.thegostsniperfr.arffornia.rocket.LevelLand;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** What the tour points at is what the player can do at that moment, whatever they or their team did before. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialGuidanceGameTests {
    private static final String FIRST_POWER = "tutorial/first_power";
    private static final BlockPos CRAFT_BARREL = new BlockPos(13, 5, 21);
    private static final BlockPos CRAFT_TABLE = new BlockPos(14, 5, 21);
    private static final BlockPos PAD = new BlockPos(17, 6, 13);
    private static final BlockPos DELIVERY_BARREL = new BlockPos(20, 5, 21);
    private static final BlockPos WORKSHOP_BARREL = new BlockPos(9, 5, 9);
    private static final BlockPos WORKSHOP_TABLE = new BlockPos(7, 5, 7);

    private TutorialGuidanceGameTests() {
    }

    private static boolean inPlot(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false) && TutorialDimension.isIn(player);
    }

    private static TutorialSession session(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).orElseThrow();
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    /** The blocks outlined on the player's client, from the packets it got: a step end clears them, a move replaces them. */
    static List<BlockPos> outlined(ServerPlayer player) {
        List<BlockPos> shown = new ArrayList<>();
        ClientPackets.sentTo(player, ClientboundTutorialActionPacket.class)
                .forEach(action -> {
                    JsonObject args = JsonParser.parseString(action.args()).getAsJsonObject();
                    if (ClientboundTutorialActionPacket.STEP_DONE.equals(action.action()) || args.has("replace")) {
                        shown.clear();
                    }
                    if ("highlight".equals(action.action()) && args.getAsJsonObject("target").has("block")) {
                        JsonArray at = args.getAsJsonObject("target").getAsJsonArray("block");
                        shown.add(new BlockPos(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()));
                    }
                });
        return shown;
    }

    private static JsonObject lastHighlight(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundTutorialActionPacket.class)
                .map(action -> JsonParser.parseString(action.args()).getAsJsonObject())
                .filter(args -> args.has("target")).reduce((earlier, later) -> later).orElseThrow();
    }

    /** What the graph page is told of the tour, from the last packet the player's client got. */
    private static Optional<ClientboundTourGoalsPacket.Tour> tourOnThePage(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundTourGoalsPacket.class)
                .reduce((earlier, later) -> later).flatMap(ClientboundTourGoalsPacket::tour);
    }

    private static void assertOutlined(GameTestHelper helper, ServerPlayer player, BlockPos expected, String why) {
        helper.assertTrue(List.of(expected).equals(outlined(player)), why + ": expected only " + expected.toShortString() + ", got " + outlined(player));
    }

    /** Places a block as a player's click does; false when a rule refused it. */
    private static boolean place(ServerPlayer player, BlockPos relative, Block block) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = session(player).origin().offset(relative);
        BlockSnapshot before = BlockSnapshot.create(level.dimension(), level, pos);
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        if (EventHooks.onBlockPlace(player, before, Direction.UP)) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            return false;
        }
        block.setPlacedBy(level, pos, level.getBlockState(pos), player, new ItemStack(block));
        return true;
    }

    /** The plot has no room for the real structure, so a newcomer sees what their console becomes behind the factory. */
    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance")
    public static void aFinishedSpaceElevatorStandsBehindTheTourAndServesNoGoal(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    ServerLevel level = player.serverLevel();
                    BlockPos tower = session(player).plot().tower().orElseThrow();
                    level.getChunk(tower);

                    helper.assertTrue(level.getBlockEntity(tower) instanceof SpaceElevatorBlockEntity built && built.isPowered()
                            && built.builtPhase() == ElevatorPhases.LAST && built.getLinkedProgressionId() <= 0, "a whole tower linked to no team");
                    helper.assertTrue(tower.getZ() < session(player).origin().getZ(), "it stands past the plot's edge, out of the player's way");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance")
    public static void theTourOutlinesTheBarrelThenTheTableThenThePadAsTheElevatorGetsMade(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> Tutorials.goTo(player, "craft_elevator"))
                .thenWaitUntil(() -> assertOutlined(helper, player, CRAFT_BARREL, "nothing in hand"))
                .thenExecute(() -> {
                    player.getInventory().add(new ItemStack(Items.IRON_INGOT, 4));
                    player.getInventory().add(new ItemStack(Items.COPPER_INGOT, 4));
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    assertOutlined(helper, player, CRAFT_BARREL, "the chest is still missing");
                    player.getInventory().add(new ItemStack(Items.CHEST));
                })
                .thenWaitUntil(() -> assertOutlined(helper, player, CRAFT_TABLE, "every ingredient in hand"))
                .thenExecute(() -> {
                    player.getInventory().clearContent();
                    player.getInventory().add(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
                })
                .thenWaitUntil(() -> assertOutlined(helper, player, PAD, "the Space Elevator is crafted"))
                .thenExecute(() -> {
                    player.getInventory().clearContent();
                    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
                })
                .thenIdle(12)
                .thenExecute(() -> assertOutlined(helper, player, PAD, "the Space Elevator is in the other hand"))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance")
    public static void theTourOutlinesTheElevatorOnlyOnceTheDeliveryIsInHandOrInside(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Item alloy = item("create:andesite_alloy");
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(player, "craft_elevator");
                    helper.assertTrue(place(player, PAD, ModBlocks.SPACE_ELEVATOR.get()), "placed on the pad");
                    TargetMilestones.request(player, FIRST_POWER);
                    helper.assertTrue("deliver".equals(session(player).step().id()), "on the delivery, got " + session(player).step().id());
                })
                .thenWaitUntil(() -> assertOutlined(helper, player, DELIVERY_BARREL, "no item in hand"))
                .thenExecute(() -> player.getInventory().add(new ItemStack(alloy, 7)))
                .thenIdle(12)
                .thenExecute(() -> {
                    assertOutlined(helper, player, DELIVERY_BARREL, "7 of 8");
                    player.getInventory().add(new ItemStack(alloy));
                })
                .thenWaitUntil(() -> assertOutlined(helper, player, PAD, "8 of 8 in hand"))
                .thenExecute(() -> {
                    player.getInventory().clearContent();
                    var elevator = (SpaceElevatorBlockEntity) player.serverLevel().getBlockEntity(session(player).origin().offset(PAD));
                    elevator.itemHandler.setStackInSlot(0, new ItemStack(alloy, 8));
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    assertOutlined(helper, player, PAD, "8 of 8 inside the Elevator");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance_party")
    public static void aPartyThatSharesTheDeliveryIsSentToTheElevator(GameTestHelper helper) {
        ServerPlayer leader = playerOn(helper);
        ServerPlayer friend = playerOn(helper);
        Tutorials.begin(leader, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(leader), "in the plot"))
                .thenExecute(() -> {
                    helper.assertTrue(Tutorials.join(friend, session(leader)), "the friend joins");
                    Tutorials.goTo(leader, "deliver");
                    leader.getInventory().add(new ItemStack(item("create:andesite_alloy"), 4));
                    friend.getInventory().add(new ItemStack(item("create:andesite_alloy"), 4));
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    assertOutlined(helper, leader, PAD, "4 and 4 of 8");
                    leaveServer(friend);
                    leaveServer(leader);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance_party")
    public static void aFriendJoiningDoesNotLeaveTheOthersOnAnOldOutline(GameTestHelper helper) {
        ServerPlayer leader = playerOn(helper);
        ServerPlayer friend = playerOn(helper);
        Tutorials.begin(leader, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(leader), "in the plot"))
                .thenExecute(() -> Tutorials.goTo(leader, "craft_elevator"))
                .thenExecuteAfter(12, () -> {
                    leader.getInventory().add(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
                    Tutorials.join(friend, session(leader));
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    assertOutlined(helper, leader, PAD, "the leader's own outline");
                    assertOutlined(helper, friend, PAD, "the friend's outline");
                    leaveServer(friend);
                    leaveServer(leader);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance_goal")
    public static void theGraphPageGetsThePlotsGoalAndForgetsItAfterTheTour(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenIdle(2)
                .thenExecute(() -> {
                    TargetMilestones.request(player, FIRST_POWER);
                    ClientboundTourGoalsPacket.Tour inside = tourOnThePage(player).orElseThrow();
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);

                    helper.assertTrue(new ClientboundTourGoalsPacket.Tour(Optional.of(FIRST_POWER), List.of(), List.of(new ClientboundTourGoalsPacket.Goal(FIRST_POWER,
                            List.of(new ClientboundTourGoalsPacket.Cost("create:andesite_alloy", 8)), List.of("create:hand_crank")))).equals(inside), "in the plot, got " + inside);
                    helper.assertTrue(tourOnThePage(player).isEmpty(), "nothing of the tour once home");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    /** The room is kept a while for a player who lost their connection; its barrels are as they left them. */
    @GameTest(template = "platform", timeoutTicks = 1200, batch = "tutorial_guidance_resume")
    public static void aTourResumedInTheRoomKeptAfterADisconnectHasItsBarrelsFilledAgain(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(player, "deliver");
                    BlockPos origin = session(player).origin();
                    ((Container) player.serverLevel().getBlockEntity(origin.offset(DELIVERY_BARREL))).clearContent();
                    Tutorials.leave(player, TutorialHooks.LeaveReason.DISCONNECT);

                    Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

                    helper.assertTrue(origin.equals(session(player).origin()), "back in the same room");
                    helper.assertTrue(!((Container) player.serverLevel().getBlockEntity(origin.offset(DELIVERY_BARREL))).isEmpty(), "the barrel holds the delivery");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 1200, batch = "tutorial_guidance_resume")
    public static void aResumeThatCannotReachItsRoomLeavesTheTeamsGoalAlone(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long id = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        Progressions.store(player.server, new ProgressionSnapshot(id, Set.of(), 1, false, Set.of(), 1, null));
        Consumer<EntityTravelToDimensionEvent> refusal = event -> event.setCanceled(event.getEntity() == player);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(player, "deliver");
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, EntityTravelToDimensionEvent.class, refusal);
                    Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");
                })
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false), "a room was given"))
                .thenExecute(() -> {
                    NeoForge.EVENT_BUS.unregister(refusal);
                    ProgressionSnapshot team = Progressions.find(player.server, id).orElseThrow();
                    boolean travelled = TutorialDimension.isIn(player);
                    String asked = ((InMemoryProgressionBackend) ProgressionBackends.get()).targetKeyOf(player.getUUID());
                    leaveServer(player);

                    helper.assertFalse(travelled, "the travel was refused");
                    helper.assertTrue(team.targetKey() == null && asked == null, "the team's goal, got " + team.targetKey() + " and " + asked);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance")
    public static void theTourOutlinesTheWorkshopTableOnceTheCrankIngredientsAreInHand(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> Tutorials.goTo(player, "use_unlock"))
                .thenWaitUntil(() -> assertOutlined(helper, player, WORKSHOP_BARREL, "nothing in hand"))
                .thenExecute(() -> {
                    player.getInventory().add(new ItemStack(Items.OAK_PLANKS, 3));
                    player.getInventory().add(new ItemStack(item("create:andesite_alloy")));
                })
                .thenWaitUntil(() -> assertOutlined(helper, player, WORKSHOP_TABLE, "every ingredient in hand"))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }

    /** Every later step points at the pad and at the Smelter, so a piece put down elsewhere, or taken away, would make them lie. */
    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance")
    public static void thePiecesOfTheTourGoWhereItGlowsAndStayThere(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(player, "craft_elevator");
                    boolean elsewhere = place(player, new BlockPos(17, 5, 24), ModBlocks.SPACE_ELEVATOR.get());
                    String after = session(player).step().id();
                    boolean onThePad = place(player, PAD, ModBlocks.SPACE_ELEVATOR.get());
                    String then = session(player).step().id();
                    player.gameMode.destroyBlock(session(player).origin().offset(PAD));
                    boolean stands = player.serverLevel().getBlockState(session(player).origin().offset(PAD)).is(ModBlocks.SPACE_ELEVATOR.get());

                    helper.assertTrue(!elsewhere && "craft_elevator".equals(after), "refused beside the pad, step " + after);
                    helper.assertTrue(onThePad && "pick_goal".equals(then), "accepted on the pad, step " + then);
                    helper.assertTrue(stands, "the Elevator cannot be taken away");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 1200, batch = "tutorial_guidance_resume")
    public static void aTourResumedAtTheDeliveryHasItsElevatorAndItsGoal(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(player, "deliver");
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                })
                .thenIdle(20)
                .thenExecute(() -> Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test"))
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "back in a plot"))
                .thenExecute(() -> {
                    helper.assertTrue("deliver".equals(session(player).step().id()), "resumed on the delivery, got " + session(player).step().id());
                    helper.assertTrue(player.serverLevel().getBlockState(session(player).origin().offset(PAD)).is(ModBlocks.SPACE_ELEVATOR.get()),
                            "the Space Elevator to deliver to stands on the pad");
                    helper.assertTrue(FIRST_POWER.equals(session(player).sandboxTarget()), "the goal is still targeted, got " + session(player).sandboxTarget());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance_goal")
    public static void theTourGoalStaysTargetedOnceChosen(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    TargetMilestones.request(player, FIRST_POWER);

                    boolean cleared = TargetMilestones.request(player, null).join();
                    boolean other = TargetMilestones.request(player, "tutorial/first_automation").join();

                    helper.assertTrue(!cleared && !other && FIRST_POWER.equals(session(player).sandboxTarget()),
                            "the delivery step needs this goal, got " + session(player).sandboxTarget());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance_goal")
    public static void theClickThatEndsTheTourOpensNoScreenOverItsEnding(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(player, "craft_elevator");
                    place(player, PAD, ModBlocks.SPACE_ELEVATOR.get());
                    Tutorials.goTo(player, "liftoff");
                    ElevatorGoals.open(player, (SpaceElevatorBlockEntity) player.serverLevel().getBlockEntity(session(player).origin().offset(PAD)));

                    helper.assertTrue(player.containerMenu == player.inventoryMenu, "no screen, got " + player.containerMenu);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance_party")
    public static void onlyWhoLaunchesTheRocketOfTheTourHasTheirViewTakenToIt(GameTestHelper helper) {
        ServerPlayer leader = playerOn(helper);
        ServerPlayer friend = playerOn(helper);
        Tutorials.begin(leader, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(leader), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.join(friend, session(leader));
                    Tutorials.goTo(leader, "craft_elevator");
                    place(leader, PAD, ModBlocks.SPACE_ELEVATOR.get());
                    Tutorials.goTo(leader, "launch");
                    BlockPos post = session(leader).origin().offset(PAD);
                    leader.moveTo(post.getX() + 1.5, post.getY(), post.getZ() + 1.5);
                    helper.assertTrue(launchesToWatch(leader) == 0, "nothing to watch before the launch");

                    leader.gameMode.useItemOn(leader, leader.serverLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                            new BlockHitResult(post.getCenter(), Direction.UP, post, false));

                    helper.assertTrue("liftoff".equals(session(leader).step().id()), "launched, on " + session(leader).step().id());
                    helper.assertTrue(launchesToWatch(leader) == 1, "their view goes to the rocket, got " + launchesToWatch(leader));
                    helper.assertTrue(launchesToWatch(friend) == 0, "the friend keeps theirs");
                    leaveServer(friend);
                    leaveServer(leader);
                })
                .thenSucceed();
    }

    private static long launchesToWatch(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundTutorialActionPacket.class).filter(packet -> ClientboundTutorialActionPacket.WATCH_LAUNCH.equals(packet.action())).count();
    }

    /** The film's own place there is under the island the tower stands on. */
    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance")
    public static void theLaunchViewFindsAFreePlaceAroundTheRocketOfTheTour(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    ServerLevel level = player.serverLevel();
                    LevelLand land = new LevelLand(level, (x, z) -> true);
                    Vec3 rocket = session(player).plot().tower().orElseThrow().getCenter().add(0, 20, 0);
                    Vec3 inTheFactory = session(player).origin().offset(16, 3, 16).getCenter();
                    helper.assertTrue(!ClearShot.isOpen(land, inTheFactory), "the place asked for is in the ground");

                    Vec3 eye = new ClearShot().from(land, inTheFactory, rocket);

                    helper.assertTrue(eye != null && ClearShot.isOpen(land, eye) && ClearShot.isClear(land, eye, rocket), "a free place that sees the rocket, got " + eye);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    /** The page offers no Target button for a goal that is the target already, so the step must not ask for one. */
    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_guidance_goal")
    public static void aGoalTargetedBeforeTheTourAsksForItIsNotAskedAgain(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(player, "craft_elevator");
                    TargetMilestones.request(player, FIRST_POWER);
                    place(player, PAD, ModBlocks.SPACE_ELEVATOR.get());
                    helper.assertTrue("deliver".equals(session(player).step().id()), "straight to the delivery, got " + session(player).step().id());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200, batch = "tutorial_guidance_goal")
    public static void firstStepsDoesNotAskForAGoalTheTeamAlreadyTargets(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long id = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        Progressions.store(player.server, new ProgressionSnapshot(id, Set.of(), 1, false, Set.of(), 1, FIRST_POWER));

        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        Tutorials.goTo(player, "target_goal");

        helper.assertTrue("deliver_goal".equals(session(player).step().id()), "straight to the delivery, got " + session(player).step().id());
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 200, batch = "tutorial_guidance_elevator")
    public static void firstStepsOutlinesTheTeamsElevatorAndFollowsItWhenItMoves(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        PlacedElevators placed = PlacedElevators.get(player.server);
        GlobalPos first = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 3)));
        GlobalPos second = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(3, 1, 1)));
        placed.add(team, first);

        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");

        helper.startSequence()
                .thenExecute(() -> helper.assertTrue("build_foundation".equals(session(player).step().id()), "at " + session(player).step().id()))
                .thenWaitUntil(() -> assertOutlined(helper, player, first.pos(), "the kit stands"))
                .thenExecute(() -> {
                    placed.remove(first);
                    placed.add(team, second);
                })
                .thenWaitUntil(() -> assertOutlined(helper, player, second.pos(), "the kit was placed elsewhere"))
                .thenExecute(() -> helper.assertTrue(lastHighlight(player).has("text"), "the outlined block comes with its text"))
                .thenExecute(() -> placed.remove(second))
                .thenWaitUntil(() -> helper.assertTrue(outlined(player).isEmpty(), "no Elevator, no outline, got " + outlined(player)))
                .thenExecute(() -> helper.assertFalse(lastHighlight(player).has("text"), "no text may speak of an outlined block, got " + lastHighlight(player)))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }
}
