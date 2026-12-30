package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialFriends;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks.LeaveReason;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static fr.thegostsniperfr.arffornia.gametest.RocketElevatorGameTests.asks;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.status;
import static fr.thegostsniperfr.arffornia.gametest.TutorialPlotGameTests.inPlot;

/** An evening with a friend: two players of one team in the tutorials, at the launch post and at a machine. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TwoPlayersGameTests {
    private static final String FIRST_POWER = "tutorial/first_power";
    private static final BlockPos CRAFT_BARREL = new BlockPos(13, 5, 21), DELIVERY_BARREL = new BlockPos(20, 5, 21);
    private static final int GOAL = 10;
    /** The game never stops when the last test ends while the chunks around a returning player still load. */
    private static final int SETTLE_TICKS = 20;

    private TwoPlayersGameTests() {
    }

    private static TutorialSession session(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).orElseThrow();
    }

    private static String stepOf(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).map(session -> session.step().id()).orElse("(none)");
    }

    private static Container barrel(ServerPlayer player, BlockPos at) {
        return (Container) player.serverLevel().getBlockEntity(session(player).origin().offset(at));
    }

    private static int items(Container barrel) {
        return IntStream.range(0, barrel.getContainerSize()).map(slot -> barrel.getItem(slot).getCount()).sum();
    }

    private static void takeAll(ServerPlayer player, Container barrel) {
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            player.getInventory().add(barrel.removeItemNoUpdate(slot));
        }
    }

    private static long films(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundTutorialActionPacket.class).filter(packet -> packet.action().equals("camera_tour")).count();
    }

    /** The server spares a player who changes dimension until their client says it arrived, and a test client never does. */
    private static void die(GameTestHelper helper, ServerPlayer player) {
        player.hasChangedDimension();
        player.kill();
        helper.assertTrue(player.isDeadOrDying(), "dead");
    }

    private static ServerPlayer respawn(ServerPlayer player) {
        return player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
    }

    private static ServerPlayer mateOf(GameTestHelper helper, ServerPlayer player) {
        ServerPlayer mate = playerOn(helper);
        mate.setData(ModAttachments.ACTIVE_PROGRESSION, player.getData(ModAttachments.ACTIVE_PROGRESSION));
        return mate;
    }

    // ------------------------------------------------------------------ the tutorials

    @GameTest(template = "platform", timeoutTicks = 1200, batch = "two_players_tour")
    public static void matesWhoStartTheTourTogetherOrLaterEachPlayTheirOwnAndGoBackWhereTheyWere(GameTestHelper helper) {
        ServerPlayer one = playerOn(helper);
        ServerPlayer other = mateOf(helper, one);
        ServerPlayer late = mateOf(helper, one);
        one.getInventory().add(new ItemStack(Items.DIAMOND, 5));
        other.getInventory().add(new ItemStack(Items.EMERALD, 3));
        Vec3 beside = helper.absoluteVec(new Vec3(4.5, 1, 4.5));
        other.teleportTo(beside.x, beside.y, beside.z);
        Vec3 home = one.position();

        Tutorials.begin(one, TutorialUi.NEW_PLAYER, "test");
        Tutorials.begin(other, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(one) && inPlot(other), "both in a room"))
                .thenExecute(() -> {
                    helper.assertTrue(!session(one).origin().equals(session(other).origin()), "a room each");
                    helper.assertTrue(films(one) == 1 && films(other) == 1, "the film each, got " + films(one) + " and " + films(other));
                    Tutorials.goTo(one, "deliver");
                    Tutorials.begin(late, TutorialUi.NEW_PLAYER, "test");
                })
                .thenWaitUntil(() -> helper.assertTrue(inPlot(late), "the late one in a room"))
                .thenExecute(() -> {
                    helper.assertTrue("deliver".equals(stepOf(one)) && "craft_elevator".equals(stepOf(other)) && "craft_elevator".equals(stepOf(late)),
                            "each at their own step, got " + stepOf(one) + ", " + stepOf(other) + ", " + stepOf(late));
                    helper.assertTrue(films(late) == 1 && films(one) == 1, "only the late one gets a film");
                    helper.assertTrue(one.getInventory().countItem(Items.DIAMOND) == 0, "own items stay out of the room");

                    Tutorials.leave(one, LeaveReason.LEAVE);
                    Tutorials.leave(other, LeaveReason.LEAVE);

                    helper.assertTrue(one.getInventory().countItem(Items.DIAMOND) == 5 && one.getInventory().countItem(Items.EMERALD) == 0, "the first has their items");
                    helper.assertTrue(other.getInventory().countItem(Items.EMERALD) == 3 && other.getInventory().countItem(Items.DIAMOND) == 0, "the other has theirs");
                    helper.assertTrue(one.position().distanceTo(home) < 0.01 && other.position().distanceTo(beside) < 0.01, "each where they stood");
                    helper.assertTrue(inPlot(late), "the late one plays on");
                    List.of(one, other, late).forEach(TutorialContentGameTests::leaveServer);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "two_players_barrels")
    public static void whoStaysFindsInTheBarrelsWhatTheFriendWhoLeftTookAway(GameTestHelper helper) {
        ServerPlayer host = playerOn(helper);
        ServerPlayer friend = mateOf(helper, host);
        Tutorials.begin(host, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(host), "in the room"))
                .thenExecute(() -> {
                    int before = items(barrel(host, CRAFT_BARREL));
                    Tutorials.join(friend, session(host));
                    Tutorials.leave(friend, LeaveReason.LEAVE);
                    helper.assertTrue(items(barrel(host, CRAFT_BARREL)) == before, "nothing more in a barrel nobody touched, got "
                            + items(barrel(host, CRAFT_BARREL)) + " for " + before);

                    Tutorials.join(friend, session(host));
                    takeAll(friend, barrel(host, CRAFT_BARREL));
                    Tutorials.leave(friend, LeaveReason.LEAVE);
                    helper.assertTrue(!barrel(host, CRAFT_BARREL).isEmpty(), "the Space Elevator can still be made");

                    takeAll(host, barrel(host, CRAFT_BARREL));
                    Tutorials.join(friend, session(host));
                    Tutorials.leave(friend, LeaveReason.LEAVE);
                    helper.assertTrue(barrel(host, CRAFT_BARREL).isEmpty(), "nothing more for who holds it all");

                    Tutorials.goTo(host, "deliver");
                    Tutorials.join(friend, session(host));
                    barrel(host, CRAFT_BARREL).clearContent();
                    host.getInventory().clearContent();
                    takeAll(friend, barrel(host, DELIVERY_BARREL));
                    barrel(host, DELIVERY_BARREL).setItem(0, new ItemStack(Items.DIAMOND));
                    Tutorials.leave(friend, LeaveReason.LEAVE);
                    helper.assertTrue(barrel(host, DELIVERY_BARREL).countItem(Items.DIAMOND) == 1, "what the host put there stays");
                    helper.assertTrue(!barrel(host, DELIVERY_BARREL).getItem(1).isEmpty(), "the delivery can still be done");
                    helper.assertTrue(barrel(host, CRAFT_BARREL).isEmpty(), "no parts for a second Space Elevator");
                    leaveServer(friend);
                    leaveServer(host);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "two_players_second_tutorial")
    public static void aFriendCutOffInTheSecondTutorialComesBackHomeAndCanResumeWhileTheHostPlaysOn(GameTestHelper helper) {
        ServerPlayer host = playerOn(helper);
        ServerPlayer friend = mateOf(helper, host);
        GameProfile profile = friend.getGameProfile();
        friend.getInventory().add(new ItemStack(Items.EMERALD, 3));
        AtomicReference<ServerPlayer> back = new AtomicReference<>();
        Tutorials.begin(host, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(host), "in the room"))
                .thenExecute(() -> {
                    Tutorials.join(friend, session(host));
                    Tutorials.skipStep(host);
                    GameTestPlayers.leave(friend);
                    Tutorials.skipStep(host);
                    helper.assertTrue("cook_tar".equals(stepOf(host)), "the host plays on, got " + stepOf(host));

                    back.set(TutorialPlotGameTests.join(host.server, profile, helper.getLevel()));

                    helper.assertTrue(!TutorialDimension.isIn(back.get()) && back.get().getInventory().countItem(Items.EMERALD) == 3, "home with their items");
                    helper.assertTrue(status(back.get(), TutorialUi.FIRST_LINE) == TutorialStatus.PAUSED, "to resume, got " + status(back.get(), TutorialUi.FIRST_LINE));
                    Tutorials.begin(back.get(), TutorialUi.FIRST_LINE, "resume");
                })
                .thenWaitUntil(() -> helper.assertTrue(inPlot(back.get()), "in a room again"))
                .thenExecute(() -> {
                    helper.assertTrue("form_smelter".equals(stepOf(back.get())), "at the step they left, got " + stepOf(back.get()));
                    leaveServer(back.get());
                    leaveServer(host);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "two_players_death")
    public static void aFriendWhoDiesDuringTheFilmGoesHomeWithTheirItemsAndTheHostPlaysOn(GameTestHelper helper) {
        ServerPlayer host = playerOn(helper);
        ServerPlayer friend = mateOf(helper, host);
        ServerPlayer asker = playerOn(helper);
        friend.getInventory().add(new ItemStack(Items.EMERALD, 3));
        Tutorials.begin(host, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(host), "in the room"))
                .thenExecute(() -> {
                    Tutorials.join(friend, session(host));
                    TutorialFriends.ask(asker, Optional.of(friend));
                    TutorialFriends.answer(friend, Optional.of(asker), true);
                    helper.assertTrue(teleportCards(asker) == 0, "no teleport into the room");
                    die(helper, friend);

                    ServerPlayer again = respawn(friend);

                    helper.assertTrue(!TutorialDimension.isIn(again) && again.getInventory().countItem(Items.EMERALD) == 3, "home with their items");
                    helper.assertTrue(teleportCards(asker) == 1, "their mate is offered the teleport, got " + teleportCards(asker));
                    leaveServer(asker);
                    helper.assertTrue(inPlot(host) && session(host).partySize() == 1, "the host is still in the room");
                    leaveServer(again);
                    leaveServer(host);
                })
                .thenIdle(SETTLE_TICKS)
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "two_players_death")
    public static void aDeadFriendKeepsTheirItemsWhenTheHostFinishesFirst(GameTestHelper helper) {
        ServerPlayer host = playerOn(helper);
        ServerPlayer friend = mateOf(helper, host);
        friend.getInventory().add(new ItemStack(Items.EMERALD, 3));
        TutorialDef def = TutorialPlotGameTests.instanced(TutorialPlotGameTests.WAIT_FOREVER, "[]");
        Tutorials.begin(host, def.id(), "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(host), "in the room"))
                .thenExecute(() -> {
                    Tutorials.join(friend, session(host));
                    die(helper, friend);
                    Tutorials.skipStep(host);
                    helper.assertTrue(status(host, def.id()) == TutorialStatus.COMPLETED, "the host is done");

                    ServerPlayer again = respawn(friend);

                    helper.assertTrue(!TutorialDimension.isIn(again) && again.getInventory().countItem(Items.EMERALD) == 3,
                            "home with their items, got " + again.getInventory().countItem(Items.EMERALD));
                    leaveServer(again);
                    leaveServer(host);
                })
                .thenIdle(SETTLE_TICKS)
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "two_players_death")
    public static void aDeadFriendWhoseFirstStepsResumeBeforeTheRespawnKeepsTheirItems(GameTestHelper helper) {
        ServerPlayer host = playerOn(helper);
        ServerPlayer friend = mateOf(helper, host);
        friend.getInventory().add(new ItemStack(Items.EMERALD, 3));
        Tutorials.begin(friend, TutorialUi.FIRST_STEPS, "test");
        Tutorials.begin(host, TutorialPlotGameTests.instanced(TutorialPlotGameTests.WAIT_FOREVER, "[]").id(), "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(host), "in the room"))
                .thenExecute(() -> {
                    Tutorials.join(friend, session(host));
                    helper.assertTrue(inPlot(friend), "the friend too");
                    die(helper, friend);
                    Tutorials.skipStep(host);
                    helper.assertTrue(session(friend).def().id().equals(TutorialUi.FIRST_STEPS), "the first steps run again");

                    ServerPlayer again = respawn(friend);

                    helper.assertTrue(again.getInventory().countItem(Items.EMERALD) == 3 && again.getData(ModAttachments.TUTORIALS).savedInventory().isEmpty(),
                            "home with their items, got " + again.getInventory().countItem(Items.EMERALD));
                    leaveServer(again);
                    leaveServer(host);
                })
                .thenIdle(SETTLE_TICKS)
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "two_players_death")
    public static void aPlayerWhoDiesInARoomAndQuitsBeforeTheRespawnKeepsTheirItems(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        GameProfile profile = player.getGameProfile();
        player.getInventory().add(new ItemStack(Items.EMERALD, 3));
        Tutorials.begin(player, TutorialPlotGameTests.instanced(TutorialPlotGameTests.WAIT_FOREVER, "[]").id(), "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the room"))
                .thenExecute(() -> {
                    die(helper, player);
                    GameTestPlayers.leave(player);
                    ServerPlayer dead = TutorialPlotGameTests.join(helper.getLevel().getServer(), profile, helper.getLevel());

                    ServerPlayer again = respawn(dead);

                    helper.assertTrue(!TutorialDimension.isIn(again) && again.getInventory().countItem(Items.EMERALD) == 3,
                            "home with their items, got " + again.getInventory().countItem(Items.EMERALD));
                    leaveServer(again);
                })
                .thenIdle(SETTLE_TICKS)
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300, batch = "two_players_first_steps")
    public static void whatOneMateDoesInTheWorldMovesTheFirstStepsOfTheOther(GameTestHelper helper) {
        ServerPlayer builder = playerOn(helper);
        ServerPlayer mate = mateOf(helper, builder);
        long team = builder.getData(ModAttachments.ACTIVE_PROGRESSION);
        GlobalPos elevator = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 1)));
        PlacedElevators placed = PlacedElevators.get(builder.server);
        Tutorials.begin(mate, TutorialUi.FIRST_STEPS, "test");
        helper.assertTrue("craft_elevator".equals(stepOf(mate)), "at the first step, got " + stepOf(mate));

        placed.add(team, elevator);

        helper.startSequence()
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertTrue("build_foundation".equals(stepOf(mate)), "the team's Space Elevator is placed, got " + stepOf(mate));
                    placed.setPhase(elevator, ElevatorPhases.FOUNDATION);
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertTrue("target_goal".equals(stepOf(mate)), "its foundation stands, got " + stepOf(mate));
                    Progressions.recordTarget(builder.server, team, FIRST_POWER);
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertTrue("deliver_goal".equals(stepOf(mate)), "the goal is picked, got " + stepOf(mate));
                    ProgressionEventSender.milestoneCompleted(builder, FIRST_POWER);
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    placed.remove(elevator);
                    helper.assertTrue(status(mate, TutorialUi.FIRST_STEPS) == TutorialStatus.COMPLETED, "delivered, got " + status(mate, TutorialUi.FIRST_STEPS));
                    leaveServer(mate);
                    leaveServer(builder);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300, batch = "two_players_first_steps")
    public static void aPlankInHandDoesNotFinishTheLineAtHomeInTheMiddleOfAStep(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE_HOME, "test");
        String before = stepOf(player);

        player.getInventory().add(new ItemStack(ModItems.TARRED_PLANK.get()));

        helper.runAfterDelay(12, () -> {
            String after = stepOf(player);
            leaveServer(player);
            helper.assertTrue("smelter".equals(before) && "smelter".equals(after), "still at the smelter, got " + before + " then " + after);
            helper.succeed();
        });
    }

    private static long teleportCards(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundTutorialCardPacket.class).filter(packet -> packet.card() == ClientboundTutorialCardPacket.Card.TELEPORT).count();
    }

    @GameTest(template = "platform")
    public static void theTeleportToAFriendInATutorialIsOfferedAgainWhenTheyAreBack(GameTestHelper helper) {
        ServerPlayer asker = TutorialPlotGameTests.equipped(helper);
        ServerPlayer friend = TutorialPlotGameTests.equipped(helper);
        TutorialFriends.ask(asker, Optional.of(friend));
        TutorialFriends.answer(friend, Optional.of(asker), true);
        long offered = teleportCards(asker);

        friend.setServerLevel(helper.getLevel().getServer().getLevel(TutorialDimension.LEVEL));
        boolean isTakenDuring = TutorialFriends.teleport(asker, Optional.of(friend));
        long during = teleportCards(asker);
        friend.setServerLevel(helper.getLevel());
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(friend, TutorialDimension.LEVEL, helper.getLevel().dimension()));
        long after = teleportCards(asker);
        boolean isTakenAfter = TutorialFriends.teleport(asker, Optional.of(friend));
        boolean isTakenTwice = TutorialFriends.teleport(asker, Optional.of(friend));

        TutorialPlotGameTests.leaveServer(asker);
        TutorialPlotGameTests.leaveServer(friend);
        helper.assertTrue(!isTakenDuring && offered == 1 && during == 1, "not into a tutorial, and no card meanwhile, got " + offered + " then " + during);
        helper.assertTrue(after == 2, "a new card when the friend is back, got " + after);
        helper.assertTrue(isTakenAfter && !isTakenTwice, "it works, once");
        helper.succeed();
    }

    // ------------------------------------------------------------------ the launch post

    private static void deliverByClick(FakePlayer player, SpaceElevatorMenu menu) {
        int slot = 70 + 27 + player.getInventory().findSlotMatchingItem(new ItemStack(Items.IRON_INGOT));
        menu.clicked(slot, 0, ClickType.PICKUP, player);
    }

    @GameTest(template = SpaceElevatorBuildGameTests.PLATFORM, batch = "two_players_elevator")
    public static void twoMatesWhoBringTheLastPartsAndBothPressLaunchLoseNothingAndLaunchOnce(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer one = SpaceElevatorBuildGameTests.builder(helper, team);
        FakePlayer other = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, one, team, asks("iron_ingot", GOAL));
        String goal = elevator.getCachedMilestoneDetails().key();
        SpaceElevatorMenu first = SpaceElevatorBuildGameTests.openMenu(one, elevator);
        SpaceElevatorMenu second = SpaceElevatorBuildGameTests.openMenu(other, elevator);
        List.of(one, other).forEach(player -> player.getInventory().clearContent());
        one.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        other.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 7));

        deliverByClick(one, first);
        deliverByClick(other, second);

        int stored = elevator.countItems(Items.IRON_INGOT), kept = count(one, Items.IRON_INGOT) + count(other, Items.IRON_INGOT);
        helper.assertTrue(stored == GOAL && kept == 4, "10 on the quay and 4 kept, got " + stored + " and " + kept);

        ServerboundLaunchElevatorPacket press = new ServerboundLaunchElevatorPacket(elevator.getBlockPos());
        boolean isFirstHeard = ServerboundLaunchElevatorPacket.processOnServer(one, press);
        RocketShow flight = elevator.pad().show();
        elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, GOAL));
        boolean isSecondHeard = ServerboundLaunchElevatorPacket.processOnServer(other, press);

        helper.assertTrue(isFirstHeard && isSecondHeard, "both presses reach the post");
        helper.assertTrue(flight != null && flight.equals(elevator.pad().show()), "one flight");
        helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == GOAL, "the second press takes nothing, left " + elevator.countItems(Items.IRON_INGOT));
        helper.assertTrue(Progressions.find(one.server, team).orElseThrow().completedKeys().contains(goal), "the goal is done");
        List.of(one, other).forEach(player -> ServerPayloadChecks.forget(player.getUUID()));
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = SpaceElevatorBuildGameTests.PLATFORM, batch = "two_players_elevator")
    public static void aMateWhoChangesTeamInTheMiddleOfAGoalLosesTheScreenAndTheTeamKeepsTheParts(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer stays = SpaceElevatorBuildGameTests.builder(helper, team);
        FakePlayer goes = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, stays, team, asks("iron_ingot", GOAL));
        SpaceElevatorMenu menu = SpaceElevatorBuildGameTests.openMenu(goes, elevator);
        SpaceElevatorMenu other = SpaceElevatorBuildGameTests.openMenu(stays, elevator);
        goes.getInventory().clearContent();
        goes.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        deliverByClick(goes, menu);
        boolean wasOpen = menu.stillValid(goes);

        goes.setData(ModAttachments.ACTIVE_PROGRESSION, (long) GameTestIds.next());
        boolean isLaunchHeard = ServerboundLaunchElevatorPacket.processOnServer(goes, new ServerboundLaunchElevatorPacket(elevator.getBlockPos()));

        helper.assertTrue(wasOpen && !menu.stillValid(goes), "the screen closes for who left");
        helper.assertTrue(other.stillValid(stays), "and stays open for the mate");
        helper.assertTrue(!isLaunchHeard, "who left cannot launch");
        helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 7 && count(goes, Items.IRON_INGOT) == 0, "the 7 parts stay on the quay");
        ServerPayloadChecks.forget(goes.getUUID());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = SpaceElevatorBuildGameTests.PLATFORM, batch = "two_players_elevator", timeoutTicks = 200)
    public static void aMateStandingOnThePadIsNotShutInsideTheRocketThatComesBack(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", GOAL));
        elevator.resize(0);
        List<BlockPos> hull = ElevatorLayout.upTo(0, ElevatorPhases.LAST).stream().filter(cell -> cell.look() == PartLook.HULL)
                .map(cell -> SpaceElevatorBuildGameTests.world(helper, elevator, cell.local())).toList();
        int bottom = hull.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        List<BlockPos> foot = hull.stream().filter(pos -> pos.getY() == bottom).toList();
        BlockPos middle = foot.get(foot.size() / 2);
        ServerPlayer mate = SpaceElevatorSafetyGameTests.joined(helper, new Vec3(18.5, 2, 11.5));
        RocketShow away = RocketShow.at(RocketShow.Size.ORDINARY, 0, 0);
        long justBeforeItIsBack = helper.getLevel().getGameTime() + 20 - (long) (away.timing().seated() * 20);
        elevator.pad().setShow(RocketShow.at(RocketShow.Size.ORDINARY, 0, justBeforeItIsBack));
        elevator.flightChanged();
        mate.teleportTo(middle.getX() + 0.5, bottom, middle.getZ() + 0.5);
        Cod keptFish = new Cod(EntityType.COD, helper.getLevel());
        keptFish.setFromBucket(true);
        keptFish.setNoAi(true);
        keptFish.moveTo(mate.position());
        helper.getLevel().addFreshEntity(keptFish);
        boolean isFreeBefore = helper.getLevel().noCollision(mate, mate.getBoundingBox());

        helper.runAfterDelay(30, () -> {
            boolean isBack = elevator.isRocketOnPad();
            boolean isFree = helper.getLevel().noCollision(mate, mate.getBoundingBox());
            Vec3 at = mate.position();
            keptFish.discard();
            GameTestPlayers.leave(mate);
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.assertTrue(isFreeBefore && isBack, "the pad was free, then the rocket came back: " + isFreeBefore + ", " + isBack);
            helper.assertTrue(isFree, "the mate is not inside the rocket, at " + at);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ a machine

    private static int count(FakePlayer player, Item item) {
        Inventory inventory = player.getInventory();
        return inventory.countItem(item) + (player.containerMenu.getCarried().is(item) ? player.containerMenu.getCarried().getCount() : 0);
    }

    private static int count(MultiblockMachineBlockEntity machine, Item item) {
        int count = 0;
        for (int slot = 0; slot < machine.items().getSlots(); slot++) {
            count += machine.items().getStackInSlot(slot).is(item) ? machine.items().getStackInSlot(slot).getCount() : 0;
        }
        return count;
    }

    /** One test for every framework machine: Smelter and Assembler share {@link MachineMenu}. */
    @GameTest(template = "platform")
    public static void twoMatesAtTheSameMachineScreenNeitherLoseNorDoubleAnItem(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = SmelterGameTests.formed(helper, id);
        FakePlayer one = SmelterGameTests.memberOf(helper, id), other = SmelterGameTests.memberOf(helper, id);
        MachineMenu first = SmelterGameTests.openFor(one, machine), second = SmelterGameTests.openFor(other, machine);
        int hotbar = first.slots.size() - 9;
        one.getInventory().setItem(0, new ItemStack(Items.RAW_GOLD, 40));
        other.getInventory().setItem(0, new ItemStack(Items.RAW_GOLD, 40));

        first.clicked(hotbar, 0, ClickType.QUICK_MOVE, one);
        second.clicked(hotbar, 0, ClickType.QUICK_MOVE, other);
        first.clicked(0, 0, ClickType.PICKUP, one);
        second.clicked(0, 0, ClickType.PICKUP, other);
        second.clicked(0, 1, ClickType.PICKUP, other);
        first.clicked(0, 0, ClickType.QUICK_MOVE, one);
        int gold = count(machine, Items.RAW_GOLD) + count(one, Items.RAW_GOLD) + count(other, Items.RAW_GOLD);

        int output = machine.type().layout().outputSlot(0);
        machine.items().setStackInSlot(output, new ItemStack(Items.IRON_INGOT, 20));
        first.clicked(output, 0, ClickType.QUICK_MOVE, one);
        second.clicked(output, 0, ClickType.QUICK_MOVE, other);
        int iron = count(machine, Items.IRON_INGOT) + count(one, Items.IRON_INGOT) + count(other, Items.IRON_INGOT);

        helper.assertTrue(gold == 80, "80 raw gold in all, got " + gold);
        helper.assertTrue(iron == 20, "20 ingots in all, got " + iron);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aStackMergedThroughAMachineScreenMarksTheMachineAsChanged(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = SmelterGameTests.formed(helper, id);
        FakePlayer player = SmelterGameTests.memberOf(helper, id);
        MachineMenu menu = SmelterGameTests.openFor(player, machine);
        LevelChunk chunk = helper.getLevel().getChunkAt(machine.getBlockPos());
        int hotbar = menu.slots.size() - 9;
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_GOLD, 10));
        player.getInventory().setItem(0, new ItemStack(Items.RAW_GOLD, 5));

        chunk.setUnsaved(false);
        menu.clicked(hotbar, 0, ClickType.QUICK_MOVE, player);
        boolean isMarkedAfterAdding = chunk.isUnsaved();

        int output = machine.type().layout().outputSlot(0);
        machine.items().setStackInSlot(output, new ItemStack(Items.IRON_INGOT, 20));
        for (int slot = 0; slot < 36; slot++) {
            player.getInventory().setItem(slot, slot == 0 ? new ItemStack(Items.IRON_INGOT, 60) : new ItemStack(Items.COBBLESTONE, 64));
        }
        chunk.setUnsaved(false);
        menu.clicked(output, 0, ClickType.QUICK_MOVE, player);
        boolean isMarkedAfterTaking = chunk.isUnsaved();

        helper.assertTrue(machine.items().getStackInSlot(0).getCount() == 15 && machine.items().getStackInSlot(output).getCount() == 16,
                "5 added and 4 taken, got " + machine.items().getStackInSlot(0) + " and " + machine.items().getStackInSlot(output));
        helper.assertTrue(isMarkedAfterAdding && isMarkedAfterTaking, "the machine is marked as changed after both: " + isMarkedAfterAdding + ", " + isMarkedAfterTaking);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void slagPartlyTakenFromASettlingTankMarksTheTankAsChanged(GameTestHelper helper) {
        SettlingTankBlockEntity tank = SettlingTankGameTests.formed(helper, SettlingTankGameTests.SMALLEST);
        FakePlayer player = SettlingTankGameTests.player(helper, GameTestIds.next());
        AbstractContainerMenu menu = tank.createMenu(1, player.getInventory(), player);
        LevelChunk chunk = helper.getLevel().getChunkAt(tank.getBlockPos());
        menu.slots.getFirst().set(new ItemStack(Items.IRON_INGOT, 20));
        for (int slot = 0; slot < 36; slot++) {
            player.getInventory().setItem(slot, slot == 0 ? new ItemStack(Items.IRON_INGOT, 60) : new ItemStack(Items.COBBLESTONE, 64));
        }

        chunk.setUnsaved(false);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);

        helper.assertTrue(menu.slots.getFirst().getItem().getCount() == 16 && chunk.isUnsaved(), "4 taken and the tank marked, got " + menu.slots.getFirst().getItem());
        helper.succeed();
    }
}
