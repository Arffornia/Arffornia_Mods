package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.network.ClientboundAfterTourPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket.Status;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.paths.InMemoryPathsClient;
import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.paths.PlayerPath;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** The four paths a newcomer meets: they leave with one, and a silent website leaves them free. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class PathMeetingGameTests {
    private PathMeetingGameTests() {
    }

    static Optional<ClientboundPathsPacket> shown(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundPathsPacket.class).reduce((earlier, later) -> later);
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aPlayerLeavesTheMeetingWithTheirPathItsKitAndATitle(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        TutorialUi.request(player, Request.PATHS, "");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(shown(player).isPresent(), "the paths are on screen"))
                .thenExecute(() -> {
                    helper.assertTrue(shown(player).get().offers().size() == 4 && shown(player).get().active().isEmpty(), "four paths, none chosen yet");
                    helper.assertTrue(shown(player).get().offers().stream().noneMatch(offer -> offer.kit().isEmpty() || offer.titles().isEmpty()), "each shows its kit and its titles");
                    TutorialUi.request(player, Request.PATH_CHOICE, "frontier");
                })
                .thenWaitUntil(() -> helper.assertTrue(shown(player).get().status() == Status.CHOSEN, "the choice is answered"))
                .thenExecute(() -> {
                    helper.assertTrue(PathMeeting.known(player).equals(Optional.of(PlayerPath.FRONTIER)), "on the path they chose");
                    helper.assertTrue(shown(player).get().standing().map(standing -> standing.level() == 1).orElse(false), "at its first level");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aPathThatDoesNotExistChangesNothing(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        TutorialUi.request(player, Request.PATH_CHOICE, "../admin");

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(shown(player).isEmpty() && PathMeeting.known(player).isEmpty(), "ignored");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void leavingTheTourOpensThePathsToWhoHasNone(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> Tutorials.leave(player, TutorialHooks.LeaveReason.SKIP_TUTORIAL))
                .thenWaitUntil(() -> helper.assertTrue(shown(player).map(ClientboundPathsPacket::status).equals(Optional.of(Status.OPEN)), "the paths open"))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }

    private static Optional<NextStep> toldNext(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundAfterTourPacket.class).map(ClientboundAfterTourPacket::next).findFirst();
    }

    /** They had played the first steps before: only their path is left to say what to do. */
    @GameTest(template = "platform", timeoutTicks = 900)
    public static void whoReplaysTheTourToItsEndIsToldTheNextQuestOfTheirPath(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        PathMeeting.client().choose(player.getUUID(), "grower").join();
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        Tutorials.leave(player, TutorialHooks.LeaveReason.SKIP_TUTORIAL);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "in the plot"))
                .thenExecute(() -> Tutorials.goTo(player, "liftoff"))
                .thenWaitUntil(() -> helper.assertTrue(toldNext(player).isPresent(), "told what is next"))
                .thenExecute(() -> {
                    helper.assertTrue(!TutorialDimension.isIn(player), "home");
                    helper.assertTrue(shown(player).isEmpty(), "their path is not asked again");
                    helper.assertTrue(toldNext(player).get().show() == NextStep.Show.PATHS, "a quest of their path, got " + toldNext(player).get());
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void leavingTheTourOpensNothingToWhoHasAPath(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        PathMeeting.client().choose(player.getUUID(), "grower").join();
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> Tutorials.leave(player, TutorialHooks.LeaveReason.SKIP_TUTORIAL))
                .thenWaitUntil(() -> helper.assertTrue(PathMeeting.known(player).isPresent(), "their path was read after the tour"))
                .thenExecute(() -> {
                    helper.assertTrue(shown(player).isEmpty(), "nothing opens");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aSilentWebsiteIsSaidWhenAskedAndNeverInterruptsAfterTheTour(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        ((InMemoryPathsClient) PathMeeting.client()).goDownFor(player.getUUID());
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        Tutorials.leave(player, TutorialHooks.LeaveReason.SKIP_TUTORIAL);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> Tutorials.leave(player, TutorialHooks.LeaveReason.SKIP_TUTORIAL))
                .thenWaitUntil(() -> helper.assertTrue(toldNext(player).isPresent(), "told what is next all the same"))
                .thenExecute(() -> {
                    helper.assertTrue(shown(player).isEmpty(), "no page opens by itself");
                    TutorialUi.request(player, Request.PATHS, "");
                })
                .thenWaitUntil(() -> helper.assertTrue(shown(player).map(ClientboundPathsPacket::status).equals(Optional.of(Status.UNAVAILABLE)), "said on screen"))
                .thenExecute(() -> leaveServer(player))
                .thenSucceed();
    }
}
