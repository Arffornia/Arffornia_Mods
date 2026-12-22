package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.LaunchConfig;
import fr.thegostsniperfr.arffornia.launch.LaunchLedger;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The live launch on the real progression path and the real network. Each test has its own batch: they share the
 * server's one launch ledger and its config. The rules over time (spacing, restart, absence) are in {@code LaunchLedgerTest}.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class LiveLaunchGameTests {
    private static final String PLATFORM = "platform";
    private static final String ONCE = "live_launch_once";
    private static final String ABSENT = "live_launch_absent";
    private static final String OFF = "live_launch_off";
    private static final String STAGE = "live_launch_stage";
    private static final String DIRECTION = "live_launch_direction";
    /** Longer than the countdown and a check of the ledger. */
    private static final int PLAYED = 70;

    private record Client(ServerPlayer player, EmbeddedChannel channel) {
        List<ClientboundLiveLaunchPacket> launches() {
            channel.runPendingTasks();
            return channel.outboundMessages().stream()
                    .filter(ClientboundCustomPayloadPacket.class::isInstance)
                    .map(packet -> ((ClientboundCustomPayloadPacket) packet).payload())
                    .filter(ClientboundLiveLaunchPacket.class::isInstance).map(ClientboundLiveLaunchPacket.class::cast).toList();
        }

        void leave() {
            player.server.getPlayerList().remove(player);
        }
    }

    private LiveLaunchGameTests() {
    }

    private static void on(ServerLevel level, LaunchConfig.Trigger trigger) {
        level.getServer().overworld().getDataStorage().set(LaunchLedger.NAME, new LaunchLedger());
        LaunchConfig.ENABLED.set(true);
        LaunchConfig.TRIGGER.set(trigger);
        LaunchConfig.COUNTDOWN_SECONDS.set(1);
        LaunchConfig.SPACING_SECONDS.set(0);
    }

    private static void off(ServerLevel level) {
        LaunchConfig.ENABLED.set(LaunchConfig.ENABLED.getDefault());
        LaunchConfig.TRIGGER.set(LaunchConfig.TRIGGER.getDefault());
        LaunchConfig.COUNTDOWN_SECONDS.set(LaunchConfig.COUNTDOWN_SECONDS.getDefault());
        LaunchConfig.SPACING_SECONDS.set(LaunchConfig.SPACING_SECONDS.getDefault());
        level.getServer().overworld().getDataStorage().set(LaunchLedger.NAME, new LaunchLedger());
    }

    @BeforeBatch(batch = ONCE)
    public static void beforeOnce(ServerLevel level) {
        on(level, LaunchConfig.Trigger.MILESTONE);
    }

    @AfterBatch(batch = ONCE)
    public static void afterOnce(ServerLevel level) {
        off(level);
    }

    @BeforeBatch(batch = ABSENT)
    public static void beforeAbsent(ServerLevel level) {
        on(level, LaunchConfig.Trigger.MILESTONE);
    }

    @AfterBatch(batch = ABSENT)
    public static void afterAbsent(ServerLevel level) {
        off(level);
    }

    @BeforeBatch(batch = OFF)
    public static void beforeOff(ServerLevel level) {
        on(level, LaunchConfig.Trigger.MILESTONE);
        LaunchConfig.ENABLED.set(false);
    }

    @AfterBatch(batch = OFF)
    public static void afterOff(ServerLevel level) {
        off(level);
    }

    @BeforeBatch(batch = STAGE)
    public static void beforeStage(ServerLevel level) {
        on(level, LaunchConfig.Trigger.STAGE);
    }

    @AfterBatch(batch = STAGE)
    public static void afterStage(ServerLevel level) {
        off(level);
    }

    @BeforeBatch(batch = DIRECTION)
    public static void beforeDirection(ServerLevel level) {
        on(level, LaunchConfig.Trigger.MILESTONE);
    }

    @AfterBatch(batch = DIRECTION)
    public static void afterDirection(ServerLevel level) {
        off(level);
    }

    private static Client join(GameTestHelper helper, long progression) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "launch" + GameTestIds.next()), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progression);
        return new Client(player, channel);
    }

    private static long progression(MinecraftServer server) {
        long id = GameTestIds.next();
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of("already_done"), 1));
        return id;
    }

    private static void complete(MinecraftServer server, long id, String milestone) {
        Progressions.store(server, Progressions.find(server, id).orElseThrow().withCompletedKey(milestone));
    }

    @GameTest(template = PLATFORM, batch = ONCE, timeoutTicks = 300)
    public static void everyoneOnlineSeesACompletedMilestoneOnceEvenWhenTheWebsiteRepeatsIt(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progression(server);
        Client member = join(helper, id);
        Client stranger = join(helper, ModAttachments.NO_PROGRESSION);

        complete(server, id, "press");

        helper.runAfterDelay(PLAYED, () -> {
            Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of("already_done"), 1));
            complete(server, id, "press");
        });
        helper.runAfterDelay(PLAYED * 2, () -> {
            int toMember = member.launches().size();
            int toStranger = stranger.launches().size();
            member.leave();
            stranger.leave();
            helper.assertTrue(toMember == 1, "launches the team saw: " + toMember);
            helper.assertTrue(toStranger == 1, "launches another player saw: " + toStranger);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = ABSENT, timeoutTicks = 300)
    public static void anAbsentTeamsLaunchWaitsForItsNextLogin(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progression(server);
        Client stranger = join(helper, ModAttachments.NO_PROGRESSION);

        complete(server, id, "press");

        helper.runAfterDelay(PLAYED, () -> {
            int whileAway = stranger.launches().size();
            Client member = join(helper, id);
            helper.runAfterDelay(PLAYED, () -> {
                int once = stranger.launches().size();
                member.leave();
                stranger.leave();
                helper.assertTrue(whileAway == 0, "launches while the team was away: " + whileAway);
                helper.assertTrue(once == 1, "launches once it came back: " + once);
                helper.succeed();
            });
        });
    }

    @GameTest(template = PLATFORM, batch = OFF)
    public static void nothingIsQueuedWhileTheLaunchIsOff(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progression(server);

        complete(server, id, "press");

        helper.assertTrue(LaunchLedger.get(server).waiting().isEmpty(), "progress made while off must not launch later");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = STAGE)
    public static void withTheStageTriggerOnlyAnOpenedStageIsQueued(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progression(server);

        complete(server, id, "press");
        int afterMilestone = LaunchLedger.get(server).waiting().size();
        Progressions.store(server, Progressions.find(server, id).orElseThrow().withOpenStage(3));

        List<LaunchLedger.Launch> waiting = LaunchLedger.get(server).waiting();
        helper.assertTrue(afterMilestone == 0, "queued for a milestone: " + afterMilestone);
        helper.assertTrue(waiting.size() == 1 && waiting.getFirst().openedStage() == 3, "queued for stage 3: " + waiting);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = DIRECTION, timeoutTicks = 300)
    public static void onlyAClientThatHoldsTheElevatorsChunkIsToldWhereItStands(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progression(server);
        Client near = join(helper, id);
        Client far = join(helper, ModAttachments.NO_PROGRESSION);
        Client elsewhere = join(helper, ModAttachments.NO_PROGRESSION);
        BlockPos elevator = helper.absolutePos(BlockPos.ZERO);
        PlacedElevators.get(server).add(id, GlobalPos.of(helper.getLevel().dimension(), elevator));
        near.player().teleportTo(helper.getLevel(), elevator.getX(), elevator.getY(), elevator.getZ(), 0, 0);
        far.player().teleportTo(helper.getLevel(), elevator.getX() - 3000, 200, elevator.getZ(), 0, 0);
        elsewhere.player().teleportTo(server.getLevel(Level.NETHER), 0, 200, 0, 0, 0);

        // A mock client never says it received its chunks, and the server sends no more until it does.
        for (int tick = 1; tick < 40; tick++) {
            helper.runAfterDelay(tick, () -> near.player().connection.chunkSender.onChunkBatchReceivedByClient(64));
        }
        helper.runAfterDelay(40, () -> complete(server, id, "press"));

        helper.runAfterDelay(40 + PLAYED, () -> {
            var toNear = near.launches().stream().flatMap(packet -> packet.flights().stream()).toList();
            var toFar = far.launches().stream().flatMap(packet -> packet.flights().stream()).toList();
            var toElsewhere = elsewhere.launches().stream().flatMap(packet -> packet.flights().stream()).toList();
            near.leave();
            far.leave();
            elsewhere.leave();
            PlacedElevators.get(server).remove(GlobalPos.of(helper.getLevel().dimension(), elevator));
            helper.assertTrue(toNear.size() == 1 && toNear.getFirst().elevator().equals(Optional.of(elevator)), "beside the Elevator: " + toNear);
            helper.assertTrue(toFar.size() == 1 && toFar.getFirst().elevator().isEmpty() && toFar.getFirst().bearing().equals(Optional.of(9)),
                    "3000 blocks west of it, only east: " + toFar);
            helper.assertTrue(toElsewhere.size() == 1 && toElsewhere.getFirst().elevator().isEmpty() && toElsewhere.getFirst().bearing().isEmpty(),
                    "in the Nether, no direction: " + toElsewhere);
            helper.succeed();
        });
    }
}
