package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks.LeaveReason;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** The tour's opening film: once by itself, again from the menu, and nobody waits for it. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialFilmGameTests {
    private TutorialFilmGameTests() {
    }

    private static boolean inPlot(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false) && TutorialDimension.isIn(player);
    }

    private static String stepOf(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).map(s -> s.step().id()).orElse("(none)");
    }

    private static long films(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundTutorialActionPacket.class).filter(packet -> packet.action().equals("camera_tour")).count();
    }

    /** What the player's client was last told about their own body: hidden for a film, or shown. */
    private static boolean bodyHidden(ServerPlayer player) {
        List<JsonObject> told = ClientPackets.sentTo(player, ClientboundTutorialActionPacket.class)
                .filter(packet -> packet.action().equals(ClientboundTutorialActionPacket.CINEMATIC_BODY))
                .map(packet -> JsonParser.parseString(packet.args()).getAsJsonObject())
                .filter(args -> args.get("player").getAsString().equals(player.getUUID().toString())).toList();
        return !told.isEmpty() && told.getLast().get("seconds").getAsFloat() > 0;
    }

    private static boolean trackerHidden(ServerPlayer player) {
        return !ClientPackets.sentTo(player, ClientboundTutorialStepPacket.class).toList().getLast().visible();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_film_once")
    public static void theFilmPlaysByItselfOnTheFirstStartOnlyAndAgainFromTheMenu(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        TutorialUi.request(player, Request.WELCOME, "tour");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    helper.assertTrue(films(player) == 1, "one film on the first start, got " + films(player));
                    helper.assertTrue(bodyHidden(player), "the body is hidden while its player watches");
                    helper.assertTrue("craft_elevator".equals(stepOf(player)), "the first step is ready behind the film, got " + stepOf(player));
                    Tutorials.skipTutorial(player, TutorialUi.NEW_PLAYER);
                })
                .thenIdle(5)
                .thenExecute(() -> TutorialUi.request(player, Request.BEGIN, TutorialUi.NEW_PLAYER.toString()))
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot again"))
                .thenExecute(() -> {
                    helper.assertTrue("craft_elevator".equals(stepOf(player)), "a new start, got " + stepOf(player));
                    helper.assertTrue(films(player) == 1, "no second film by itself, got " + films(player));

                    TutorialUi.request(player, Request.PREVIEW, "");

                    helper.assertTrue(films(player) == 2, "the menu plays it again, got " + films(player));
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_film_leave")
    public static void leavingDuringTheFilmShowsTheBodyAndHidesTheTrackerAndAResumePlaysNoFilm(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in the plot"))
                .thenExecute(() -> {
                    helper.assertTrue(bodyHidden(player), "watching the film");

                    Tutorials.leave(player, LeaveReason.LEAVE);

                    helper.assertTrue(!bodyHidden(player), "the body shows again");
                    helper.assertTrue(trackerHidden(player), "the client is told to drop the film and the tracker");
                    helper.assertTrue(!TutorialDimension.isIn(player), "home");
                })
                .thenIdle(5)
                .thenExecute(() -> Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test"))
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "resumed in a plot"))
                .thenExecute(() -> {
                    helper.assertTrue(films(player) == 1, "a resume plays no film, got " + films(player));
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_film_party")
    public static void aMemberWatchingOrDisconnectingHoldsNobodyBackAndALateOneGoesStraightToTheStep(GameTestHelper helper) {
        ServerPlayer host = playerOn(helper);
        ServerPlayer watcher = playerOn(helper);
        ServerPlayer late = playerOn(helper);
        Tutorials.begin(host, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(host), "in the plot"))
                .thenExecute(() -> {
                    TutorialSession session = Tutorials.sessionOf(host.getUUID()).orElseThrow();
                    helper.assertTrue(Tutorials.join(watcher, session), "a friend joins on the first step");
                    helper.assertTrue(films(watcher) == 1, "and gets the film, got " + films(watcher));

                    Tutorials.skipStep(host);

                    helper.assertTrue("pick_goal".equals(stepOf(host)) && "pick_goal".equals(stepOf(watcher)),
                            "the step moves on under the film, got " + stepOf(host) + " and " + stepOf(watcher));
                    helper.assertTrue(Tutorials.join(late, session), "another friend joins later");
                    helper.assertTrue(films(late) == 0 && !bodyHidden(late), "no film in the middle of the tour, got " + films(late));

                    Tutorials.leave(watcher, LeaveReason.DISCONNECT);
                    Tutorials.skipStep(host);

                    helper.assertTrue("deliver".equals(stepOf(host)) && "deliver".equals(stepOf(late)), "the others play on, got " + stepOf(host));
                    watcher.server.getPlayerList().remove(watcher);
                    leaveServer(late);
                    leaveServer(host);
                })
                .thenSucceed();
    }
}
