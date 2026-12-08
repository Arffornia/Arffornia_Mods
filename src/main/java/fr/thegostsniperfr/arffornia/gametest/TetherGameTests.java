package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.web.TargetMilestones;
import fr.thegostsniperfr.arffornia.station.TetherLaunches;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The station's living tether: a real completed milestone queues a capsule launch, a tutorial sandbox delivery does
 * not, launches leave one every 4 s with at most 8 waiting, and only players near the tether get them. Each test has
 * its own batch: the launch queue is shared by the whole server.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TetherGameTests {
    private static final UUID ACTOR = UUID.fromString("00000000-0000-0000-0000-0000000000ab");

    private TetherGameTests() {
    }

    private static boolean queued(String name) {
        return TetherLaunches.waiting().stream().anyMatch(launch -> launch.name().equals(name));
    }

    private static TetherLaunches.Launch test(String name) {
        return new TetherLaunches.Launch(name, language -> TetherLaunches.raw(name), 0);
    }

    @BeforeBatch(batch = "tether_hook")
    public static void beforeHook(ServerLevel level) {
        TetherLaunches.clear();
    }

    @GameTest(template = "platform", batch = "tether_hook")
    public static void aCompletedMilestoneQueuesACapsuleLaunch(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        InMemoryProgressionBackend backend = ProgressionBackends.fake();
        int team = GameTestIds.next();
        String key = "gametest/tether_" + team;
        backend.putModelMilestone(key, 1);
        ProgressionModels.apply(server, ProgressionModel.of(backend.model(), "test-" + key));
        backend.createProgression(team);
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false));

        MilestoneResult result = ProgressionEventSender.milestoneCompleted(server, team, key, ACTOR);

        helper.assertTrue(result == MilestoneResult.COMPLETED, "The milestone is completed, got " + result);
        helper.assertTrue(queued(key), "A completed milestone queues a capsule launch");
        helper.succeed();
    }

    @BeforeBatch(batch = "tether_sandbox")
    public static void beforeSandbox(ServerLevel level) {
        TetherLaunches.clear();
    }

    @GameTest(template = "platform", timeoutTicks = 300, batch = "tether_sandbox")
    public static void aTutorialSandboxDeliveryLaunchesNoCapsule(GameTestHelper helper) {
        ServerPlayer player = TutorialPlotGameTests.equipped(helper);
        TutorialDef def = TutorialPlotGameTests.instanced(TutorialPlotGameTests.WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");
        String key = "tether_sandbox_" + GameTestIds.next();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialPlotGameTests.inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    helper.assertTrue(TargetMilestones.request(player, key).join(), "targeted in the sandbox");
                    MilestoneResult result = ProgressionEventSender.milestoneCompleted(player, key);
                    helper.assertTrue(result == MilestoneResult.COMPLETED, "delivered in the sandbox, got " + result);
                    helper.assertTrue(TetherLaunches.waiting().isEmpty(), "a sandbox delivery launches no capsule");
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    TutorialPlotGameTests.leaveServer(player);
                })
                .thenSucceed();
    }

    @BeforeBatch(batch = "tether_rate")
    public static void beforeRate(ServerLevel level) {
        TetherLaunches.clear();
    }

    @GameTest(template = "platform", timeoutTicks = 200, batch = "tether_rate")
    public static void launchesLeaveOneEveryFourSecondsAndExtrasAreDropped(GameTestHelper helper) {
        int accepted = 0;
        for (int i = 0; i < TetherLaunches.CAPACITY + 2; i++) {
            if (TetherLaunches.offer(test("rate_" + i))) {
                accepted++;
            }
        }

        helper.assertTrue(accepted == TetherLaunches.CAPACITY, "8 launches wait, the extras are dropped; accepted " + accepted);
        helper.runAfterDelay(40, () -> helper.assertTrue(TetherLaunches.waiting().size() == TetherLaunches.CAPACITY - 1,
                "one launch left at once, the next waits 4 s; waiting " + TetherLaunches.waiting().size()));
        helper.runAfterDelay(TetherLaunches.INTERVAL_TICKS + 20, () -> {
            helper.assertTrue(TetherLaunches.waiting().size() == TetherLaunches.CAPACITY - 2,
                    "a second launch left after 4 s; waiting " + TetherLaunches.waiting().size());
            helper.assertTrue(!queued("rate_0") && !queued("rate_1") && queued("rate_2"), "launches leave in order");
            TetherLaunches.clear();
            helper.succeed();
        });
    }

    @BeforeBatch(batch = "tether_range")
    public static void beforeRange(ServerLevel level) {
        TetherLaunches.clear();
    }

    @AfterBatch(batch = "tether_range")
    public static void afterRange(ServerLevel level) {
        PlacedZones.get(level.getServer()).forget(StationConfig.zone());
        TetherLaunches.clear();
    }

    @GameTest(template = "platform", timeoutTicks = 200, batch = "tether_range")
    public static void onlyPlayersNearTheTetherInItsDimensionGetTheLaunch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos anchor = helper.absolutePos(new BlockPos(2, 1, 2));
        PlacedZones.get(server).put(new PlacedZones.Placed(StationConfig.zone(), level.dimension(), anchor, anchor, 180f,
                new BoundingBox(anchor.getX() - 1, anchor.getY() - 1, anchor.getZ() - 1, anchor.getX() + 1, anchor.getY() + 1, anchor.getZ() + 1)));
        TetherLaunches.Line line = TetherLaunches.line(server).orElseThrow(() -> new IllegalStateException("no tether line"));
        Vec3 axis = line.axis();
        ServerPlayer near = player(helper, level, axis.add(20, 0, 30));
        ServerPlayer high = player(helper, level, axis.add(100, 180, 0));
        ServerPlayer far = player(helper, level, axis.add(300, 0, 0));
        ServerLevel nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        ServerPlayer elsewhere = nether == null ? null : player(helper, nether, axis);

        List<ServerPlayer> recipients = TetherLaunches.recipients(line);
        TetherLaunches.offer(test("range"));

        helper.assertTrue(line.summitY() - axis.y > 200, "the station's manifest gives the tether's height, got " + (line.summitY() - axis.y));
        helper.assertTrue(recipients.contains(near), "a player near the tether base gets the launch");
        helper.assertTrue(recipients.contains(high), "a player beside the tether high up gets the launch");
        helper.assertTrue(!recipients.contains(far), "a player 300 blocks away does not");
        helper.assertTrue(elsewhere == null || !recipients.contains(elsewhere), "a player in another dimension does not");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(TetherLaunches.waiting().isEmpty(), "the launch was sent");
            for (ServerPlayer player : new ServerPlayer[]{near, high, far, elsewhere}) {
                if (player != null) {
                    TutorialPlotGameTests.leaveServer(player);
                }
            }
            helper.succeed();
        });
    }

    private static ServerPlayer player(GameTestHelper helper, ServerLevel level, Vec3 at) {
        ServerPlayer player = TutorialPlotGameTests.join(helper.getLevel().getServer(),
                new GameProfile(UUID.randomUUID(), "tether" + GameTestIds.next()), level);
        player.teleportTo(level, at.x, at.y, at.z, 0, 0);
        return player;
    }
}
