package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorGoals;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.network.ClientboundElevatorGoalPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.web.TargetMilestones;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.payload.AdvancedOpenScreenPayload;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** A team always sees its current goal: the HUD line and every open Space Elevator follow targeting and delivery. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TeamGoalGameTests {
    private static final String PLATFORM = "platform";
    /** Its own batch: an Elevator here would stand in the footprint of a neighbouring test that builds a whole one. */
    private static final String BATCH = "teamGoal";
    private static final BlockPos ELEVATOR = new BlockPos(2, 1, 2);

    private TeamGoalGameTests() {
    }

    /** An online player and everything the server sent them. */
    private record Member(ServerPlayer player) {
        <T extends CustomPacketPayload> Optional<T> last(Class<T> type) {
            return ClientPackets.sentTo(player, type).reduce((before, after) -> after);
        }

        String hud() {
            return last(ClientboundUpdateTargetNamePacket.class)
                    .map(goal -> goal.kind() + ":" + goal.targetName().getString()).orElse("nothing sent");
        }

        void leave() {
            player.server.getPlayerList().remove(player);
        }
    }

    private static InMemoryProgressionBackend backend() {
        return ProgressionBackends.fake();
    }

    private static String key(String name, int id) {
        return "gametest_goal_" + id + "/" + name;
    }

    private static String shown(String name, int id) {
        return "MILESTONE:" + key(name, id);
    }

    /** A connected player of team {@code progressionId}; take them out of the player list when done. */
    static ServerPlayer join(GameTestHelper helper, int progressionId) {
        return member(helper, progressionId).player();
    }

    private static Member member(GameTestHelper helper, int progressionId) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "goal" + GameTestIds.next()), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        Vec3 beside = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.teleportTo(helper.getLevel(), beside.x, beside.y, beside.z, 0, 0);
        backend().linkPlayer(player.getUUID(), progressionId);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) progressionId);
        return new Member(player);
    }

    /** {@code first} opens {@code second}; both ask for one iron ingot. */
    private static void team(GameTestHelper helper, int id) {
        MinecraftServer server = helper.getLevel().getServer();
        backend().createProgression(id).setOpenStage(id, 1);
        publish(server, id, "first");
        publish(server, id, "second", key("first", id));
        ProgressionModels.apply(server, ProgressionModel.of(backend().model(), "goal-" + id));
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of(), 1));
    }

    private static void publish(MinecraftServer server, int id, String name, String... requires) {
        backend().putModelMilestone(key(name, id), 1, requires);
        backend().putMilestone(new ArfforniaApiDtos.MilestoneDetails(GameTestIds.next(), key(name, id), name, "", 1, 1, 0, List.of(),
                List.of(new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron Ingot", 1))));
    }

    private static SpaceElevatorBlockEntity elevator(GameTestHelper helper, int id) {
        helper.setBlock(ELEVATOR, ModBlocks.SPACE_ELEVATOR.get());
        SpaceElevatorBlockEntity elevator = helper.getBlockEntity(ELEVATOR);
        elevator.linkToProgression(id);
        elevator.assumeBuilt(ElevatorPhases.DELIVERY_PHASE);
        elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        return elevator;
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aTargetReachesTheHudOfTheWholeTeamAndNobodyElse(GameTestHelper helper) {
        int id = GameTestIds.next();
        int otherTeam = GameTestIds.next();
        team(helper, id);
        team(helper, otherTeam);
        Member chooser = member(helper, id);
        Member teammate = member(helper, id);
        Member stranger = member(helper, otherTeam);

        TargetMilestones.request(chooser.player(), key("first", id));

        helper.succeedWhen(() -> {
            helper.assertTrue(chooser.hud().equals(shown("first", id)), "The chooser's HUD should name the target, got " + chooser.hud());
            helper.assertTrue(teammate.hud().equals(shown("first", id)), "The teammate's HUD should name the target, got " + teammate.hud());
            helper.assertFalse(stranger.hud().contains(key("first", id)), "Another team's HUD must not change, got " + stranger.hud());
            List.of(chooser, teammate, stranger).forEach(Member::leave);
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aDeliveredTargetLeavesTheHudOfTheWholeTeamEvenAfterARefresh(GameTestHelper helper) {
        int id = GameTestIds.next();
        MinecraftServer server = helper.getLevel().getServer();
        team(helper, id);
        Member courier = member(helper, id);
        Member teammate = member(helper, id);
        SpaceElevatorBlockEntity elevator = elevator(helper, id);

        TargetMilestones.request(courier.player(), key("first", id));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(teammate.hud().equals(shown("first", id)), "Targeted first, got " + teammate.hud()))
                .thenExecute(() -> ElevatorGoals.open(courier.player(), elevator))
                .thenWaitUntil(() -> helper.assertTrue(elevator.getCachedMilestoneDetails() != null, "The Elevator knows the target"))
                .thenExecute(() -> {
                    ServerboundLaunchElevatorPacket.processOnServer(courier.player(), new ServerboundLaunchElevatorPacket(elevator.getBlockPos()));
                    helper.assertTrue(courier.hud().startsWith("CHOOSE"), "The HUD asks for the next goal at once, got " + courier.hud());
                    helper.assertTrue(teammate.hud().startsWith("CHOOSE"), "The teammate's too, got " + teammate.hud());
                })
                .thenWaitUntil(() -> helper.assertTrue(backend().isCompleted(id, key("first", id)), "The website records the delivery"))
                // The website still answers the finished milestone as the target.
                .thenExecute(() -> Progressions.refreshProgression(server, id))
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(teammate.hud().startsWith("CHOOSE"), "A finished milestone never comes back, got " + teammate.hud());
                    List.of(courier, teammate).forEach(Member::leave);
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void anOpenElevatorProposesTheNextGoalAfterADeliveryThenShowsTheChosenOne(GameTestHelper helper) {
        int id = GameTestIds.next();
        team(helper, id);
        Member courier = member(helper, id);
        Member teammate = member(helper, id);
        SpaceElevatorBlockEntity elevator = elevator(helper, id);
        TargetMilestones.request(courier.player(), key("first", id));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Progressions.find(courier.player().server, id).orElseThrow().currentMilestoneId() != null, "Target read"))
                .thenExecute(() -> List.of(courier, teammate).forEach(member -> ElevatorGoals.open(member.player(), elevator)))
                .thenWaitUntil(() -> List.of(courier, teammate).forEach(member ->
                        helper.assertTrue(member.player().containerMenu instanceof SpaceElevatorMenu, "The Elevator opens")))
                .thenExecute(() -> ServerboundLaunchElevatorPacket.processOnServer(courier.player(), new ServerboundLaunchElevatorPacket(elevator.getBlockPos())))
                .thenWaitUntil(() -> {
                    ElevatorGoal goal = courier.last(ClientboundElevatorGoalPacket.class).map(ClientboundElevatorGoalPacket::goal).orElse(null);
                    helper.assertTrue(goal != null && goal.kind() == ElevatorGoal.Kind.CHOOSE, "The open screen should propose the next goals, got " + goal);
                    helper.assertTrue(goal.next().size() <= ElevatorGoal.MAX_NEXT && goal.next().getFirst().key().equals(key("second", id)),
                            "What the delivery opened comes first, got " + goal.next());
                    helper.assertTrue(goal.next().stream().noneMatch(next -> next.key().equals(key("first", id))), "A finished milestone is not proposed");
                    helper.assertTrue(elevator.getCachedMilestoneDetails() == null, "Nothing is left to launch");
                })
                .thenExecute(() -> TargetMilestones.request(courier.player(), key("second", id)))
                .thenWaitUntil(() -> {
                    for (Member member : List.of(courier, teammate)) {
                        ElevatorGoal goal = member.last(ClientboundElevatorGoalPacket.class).map(ClientboundElevatorGoalPacket::goal).orElseThrow();
                        helper.assertTrue(goal.details() != null && goal.details().key().equals(key("second", id)), "The open screen should show the new target, got " + goal);
                        helper.assertTrue(((SpaceElevatorMenu) member.player().containerMenu).goal().equals(goal), "The server's menu follows, or a resync brings the old goal back");
                    }
                    helper.assertTrue(courier.hud().equals(shown("second", id)), "So does the HUD, got " + courier.hud());
                })
                .thenExecute(() -> List.of(courier, teammate).forEach(Member::leave))
                .thenSucceed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aTargetStaysDeliverableWhenTheWebsiteStopsDescribingIt(GameTestHelper helper) {
        int id = GameTestIds.next();
        MinecraftServer server = helper.getLevel().getServer();
        team(helper, id);
        Member courier = member(helper, id);
        SpaceElevatorBlockEntity elevator = elevator(helper, id);
        TargetMilestones.request(courier.player(), key("first", id));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Progressions.find(server, id).orElseThrow().currentMilestoneId() != null, "Target read"))
                .thenExecute(() -> ElevatorGoals.open(courier.player(), elevator))
                .thenWaitUntil(() -> helper.assertTrue(elevator.getCachedMilestoneDetails() != null, "The Elevator knows the target"))
                .thenExecute(() -> {
                    backend().forgetMilestone(key("first", id));
                    // Another language is another read: the last one is still fresh.
                    courier.player().updateOptions(new ClientInformation("fr_fr", 2, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, false));
                    ElevatorGoals.refreshOpen(server, id);
                })
                .thenExecuteAfter(5, () -> {
                    ElevatorGoal goal = courier.last(ClientboundElevatorGoalPacket.class).map(ClientboundElevatorGoalPacket::goal).orElseThrow();
                    helper.assertTrue(goal.kind() == ElevatorGoal.Kind.TARGET && elevator.getCachedMilestoneDetails() != null, "Still the target, got " + goal);
                    courier.leave();
                })
                .thenSucceed();
    }

    private static boolean isToldGoalUnread(Member member) {
        return ClientPackets.vanillaSentTo(member.player(), ClientboundSystemChatPacket.class)
                .anyMatch(line -> line.content().getContents() instanceof TranslatableContents words && words.getKey().endsWith("goal_unread"));
    }

    /** Right after a restart the goal is known by its key only. Pulling the lever then did nothing, and said nothing. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theLaunchPostSaysSoWhenTheWebsiteDoesNotAnswer(GameTestHelper helper) {
        int id = GameTestIds.next();
        team(helper, id);
        Member courier = member(helper, id);
        SpaceElevatorBlockEntity elevator = elevator(helper, id);
        Progressions.recordTarget(helper.getLevel().getServer(), id, key("first", id));
        backend().forgetProgression(id);

        ElevatorGoals.launch(courier.player(), elevator);

        helper.succeedWhen(() -> {
            helper.assertTrue(isToldGoalUnread(courier), "The player hears that the goal could not be read");
            courier.leave();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theLaunchPostReadsAGoalKnownByItsKeyOnlyThenLaunches(GameTestHelper helper) {
        int id = GameTestIds.next();
        team(helper, id);
        Member courier = member(helper, id);
        SpaceElevatorBlockEntity elevator = elevator(helper, id);
        backend().setTargetMilestoneKey(courier.player().getUUID(), key("first", id));
        Progressions.recordTarget(helper.getLevel().getServer(), id, key("first", id));

        ElevatorGoals.launch(courier.player(), elevator);

        helper.succeedWhen(() -> {
            helper.assertTrue(backend().isCompleted(id, key("first", id)), "One pull is enough");
            courier.leave();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void anElevatorTakenDownBeforeItsGoalIsReadDoesNotOpen(GameTestHelper helper) {
        int id = GameTestIds.next();
        MinecraftServer server = helper.getLevel().getServer();
        team(helper, id);
        Member courier = member(helper, id);
        SpaceElevatorBlockEntity elevator = elevator(helper, id);
        Progressions.recordTarget(server, id, key("unread", id));

        helper.setBlock(ELEVATOR, Blocks.AIR);
        ElevatorGoals.open(courier.player(), elevator);

        helper.runAfterDelay(5, () -> {
            helper.assertTrue(courier.last(AdvancedOpenScreenPayload.class).isEmpty(), "Opening a menu without its block disconnects the client");
            courier.leave();
            helper.succeed();
        });
    }

    /** Alone in its batch: another test publishing a model resends every player's goal and would hide the failure. */
    @GameTest(template = PLATFORM, batch = "teamGoalSwitch")
    public static void aPlayerMovedToAnotherTeamSeesItsGoalEvenIfItsReadFails(GameTestHelper helper) {
        int id = GameTestIds.next();
        int unread = GameTestIds.next();
        MinecraftServer server = helper.getLevel().getServer();
        team(helper, id);
        team(helper, unread);
        Progressions.store(server, new ProgressionSnapshot(unread, Set.of(), null, false, Set.of(), 1).withTargetKey(key("first", unread)));
        Member member = member(helper, id);
        backend().linkPlayer(member.player().getUUID(), unread).forgetProgression(unread);

        Progressions.refreshPlayer(member.player());

        helper.succeedWhen(() -> {
            helper.assertTrue(member.hud().equals(shown("first", unread)), "The HUD shows the new team's goal, got " + member.hud());
            member.leave();
        });
    }
}
