package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundRecapPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.recap.InMemoryRecapClient;
import fr.thegostsniperfr.arffornia.recap.LoginRecap;
import fr.thegostsniperfr.arffornia.recap.Recap;
import fr.thegostsniperfr.arffornia.stats.PlaytimeTracker;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** "While you were away": one card at login when the website has something to tell, and nothing in every other case. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class LoginRecapGameTests {
    private static final long LAST_SEEN = 1_797_076_800_000L;
    private static final long LONGER_THAN_THE_TIMEOUT_NS = TimeUnit.SECONDS.toNanos(4);
    private static final Recap SOMETHING = new Recap(List.of("Your team completed “Water power”."), "Next for your team: “Copper age”.");

    private LoginRecapGameTests() {
    }

    private static InMemoryRecapClient website() {
        return (InMemoryRecapClient) LoginRecap.client();
    }

    private static List<ClientboundRecapPacket> shown(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundRecapPacket.class).toList();
    }

    private static void comesBack(ServerPlayer player) {
        player.setData(ModAttachments.PLAYTIME_COUNTED_UNTIL, LAST_SEEN);
        PlaytimeTracker.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    private static void seesNothing(GameTestHelper helper, ServerPlayer player, int after) {
        helper.startSequence()
                .thenIdle(after)
                .thenExecute(() -> {
                    helper.assertTrue(website().askedFor(player.getUUID()).size() == 1, "asked once, never again");
                    helper.assertTrue(shown(player).isEmpty(), "nothing is shown");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aPlayerWhoComesBackIsToldOnceSinceTheirLastSession(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        website().answer(player.getUUID(), """
                {"shown": true, "facts": [{"type": "team_milestones", "text": "Your team completed “Water power”."},
                  {"type": "next_step", "text": "Next for your team: “Copper age”."}]}""");

        comesBack(player);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(shown(player).isEmpty(), "the recap is shown"))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(shown(player).equals(List.of(new ClientboundRecapPacket(SOMETHING.facts(), SOMETHING.next()))), "once, with what the website said");
                    helper.assertTrue(website().askedFor(player.getUUID()).equals(List.of(new InMemoryRecapClient.Asked(LAST_SEEN, "en_us"))), "since the end of their last session");
                    helper.assertTrue(player.getData(ModAttachments.PLAYTIME_COUNTED_UNTIL) > LAST_SEEN, "the next return is told from now on");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aFirstJoinAsksForNoRecap(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        helper.assertTrue(website().askedFor(player.getUUID()).isEmpty(), "there is no last session to tell from");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aFeatureThatIsOffShowsNothing(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        comesBack(player);

        seesNothing(helper, player, 10);
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aWebsiteWithNothingToTellShowsNothing(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        website().answer(player.getUUID(), "{\"shown\": false, \"since\": \"2026-12-10T12:00:00Z\", \"facts\": []}");

        comesBack(player);

        seesNothing(helper, player, 10);
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void factsOfAnUnknownShapeShowNothing(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        website().answer(player.getUUID(), "{\"shown\": true, \"facts\": [{\"type\": \"weather\", \"text\": \"It rained.\"}, {\"type\": \"contract\", \"words\": \"Bread\"}]}");

        comesBack(player);

        seesNothing(helper, player, 10);
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aWebsiteThatFailsShowsNothing(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        website().answerLater(player.getUUID()).completeExceptionally(new IllegalStateException("down"));

        comesBack(player);

        seesNothing(helper, player, 10);
    }

    /** The timeout counts real seconds and this server runs its ticks as fast as it can: each one is held to 20 ms. */
    @GameTest(template = "platform", timeoutTicks = 400)
    public static void anAnswerAfterTheTimeoutShowsNothing(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        CompletableFuture<Recap> late = website().answerLater(player.getUUID());
        long askedAt = System.nanoTime();

        comesBack(player);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
                    helper.assertTrue(System.nanoTime() - askedAt > LONGER_THAN_THE_TIMEOUT_NS, "the website is still silent");
                })
                .thenExecute(() -> late.complete(SOMETHING))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(shown(player).isEmpty(), "too late to be shown");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void anAnswerForAPlayerWhoLeftIsDropped(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        CompletableFuture<Recap> answer = website().answerLater(player.getUUID());
        comesBack(player);
        leaveServer(player);

        answer.complete(SOMETHING);

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(shown(player).isEmpty(), "nobody is there to read it"))
                .thenSucceed();
    }
}
