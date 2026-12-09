package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.metrics.ArfforniaMetrics;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.InMemoryTutorialTelemetryClient;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.TutorialEvent;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.TutorialEventOutbox;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.TutorialTelemetry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Spec 023 telemetry: the funnel events a played tutorial leaves in the outbox, and their delivery. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialTelemetryGameTests {
    private static final Set<String> ALLOWED_FIELDS = Set.of("tutorial", "version", "step", "step_index", "seconds", "outcome", "entry", "party_size", "reason", "category", "detail");

    private TutorialTelemetryGameTests() {
    }

    private static List<TutorialEvent> eventsOf(GameTestHelper helper, FakePlayer player) {
        return TutorialEventOutbox.get(helper.getLevel().getServer()).oldest(10_000).stream().filter(e -> e.player().equals(player.getUUID())).toList();
    }

    /** Pending and already sent: the periodic flush may send a test's events to the website while it is still running. */
    private static List<TutorialEvent> reportedOf(GameTestHelper helper, FakePlayer player) {
        InMemoryTutorialTelemetryClient website = (InMemoryTutorialTelemetryClient) TutorialTelemetry.client();
        Map<UUID, TutorialEvent> byId = new LinkedHashMap<>();
        website.received().stream().filter(e -> e.player().equals(player.getUUID())).forEach(e -> byId.put(e.id(), e));
        eventsOf(helper, player).forEach(e -> byId.put(e.id(), e));
        return List.copyOf(byId.values());
    }

    @GameTest(template = "platform")
    public static void startingSkippingAStepAndLeavingLeaveTheFunnelEvents(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "funnel");
        TutorialDef def = TutorialEngineGameTests.worldTutorial(helper, "arffornia_test:tele_funnel");

        Tutorials.begin(player, def.id(), "gate");
        Tutorials.skipStep(player);
        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);

        List<TutorialEvent> events = eventsOf(helper, player);
        helper.assertTrue(events.stream().map(TutorialEvent::type).toList().equals(List.of(TutorialEvent.STARTED, TutorialEvent.STEP_DONE, TutorialEvent.LEFT)),
                "started, step done, left; got " + events.stream().map(TutorialEvent::type).toList());
        helper.assertTrue("gate".equals(events.get(0).fields().get("entry")) && "1".equals(events.get(0).fields().get("party_size")), "entry point and party size");
        helper.assertTrue("place".equals(events.get(1).fields().get("step")) && "skipped".equals(events.get(1).fields().get("outcome")), "the skipped step");
        helper.assertTrue("obtain".equals(events.get(2).fields().get("step")) && "leave".equals(events.get(2).fields().get("reason")), "left at the second step");
        helper.assertTrue(events.stream().allMatch(e -> ALLOWED_FIELDS.containsAll(e.fields().keySet())), "only the recorded fields");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aServerStopIsNotRecordedAsAPlayerQuitting(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "stopper");
        TutorialDef def = TutorialEngineGameTests.worldTutorial(helper, "arffornia_test:tele_stop");

        Tutorials.begin(player, def.id(), "command");
        Tutorials.leave(player, TutorialHooks.LeaveReason.SERVER_STOP);

        helper.assertTrue(eventsOf(helper, player).stream().noneMatch(e -> e.type().equals(TutorialEvent.LEFT)), "no left event");
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void aFinishedTutorialRecordsItsCompletionAndMetrics(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "finisher");
        TutorialDef def = TutorialEngineGameTests.worldTutorial(helper, "arffornia_test:tele_done");

        TutorialEngineGameTests.runBot(helper, player, def.id(), result -> {
            helper.assertTrue(result.passed(), "bot failed at " + result.step());
            List<TutorialEvent> events = reportedOf(helper, player);
            helper.assertTrue(events.stream().anyMatch(e -> e.type().equals(TutorialEvent.COMPLETED) && e.fields().containsKey("seconds")), "completed event");
            helper.assertTrue(events.stream().filter(e -> e.type().equals(TutorialEvent.STEP_DONE)).count() == def.steps().size(), "one event per step");
            String metrics = ArfforniaMetrics.render();
            helper.assertTrue(metrics.contains("arffornia_tutorial_completed_total{tutorial=\"arffornia_test:tele_done\"}"), "completed counter");
            helper.assertTrue(metrics.contains("arffornia_tutorial_step_seconds_count{tutorial=\"arffornia_test:tele_done\",step=\"place\",outcome=\"done\"}"), "step histogram");
            helper.assertTrue(!metrics.contains(player.getUUID().toString()), "no player id in the metrics");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void aRestartInTheWorldDoesNotReportTheStepsItPassesAgain(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "restarter");
        player.getInventory().add(Items.EMERALD.getDefaultInstance());
        TutorialDef def = TutorialEngineGameTests.register("arffornia_test:tele_restart", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Test"}, "minutes": 1, "space": {"type": "world"},
                 "steps": [
                   {"id": "hold", "objective": {"en": "Hold one"}, "skip_if": [{"type": "has_item", "item": "minecraft:emerald"}],
                    "complete_when": {"trigger": "item_obtained", "item": "minecraft:emerald"},
                    "solution": [{"type": "obtain_item", "item": "minecraft:emerald"}]},
                   {"id": "keep", "objective": {"en": "Keep it"}, "skip_if": [{"type": "has_item", "item": "minecraft:emerald"}],
                    "complete_when": {"trigger": "item_obtained", "item": "minecraft:emerald"},
                    "solution": [{"type": "obtain_item", "item": "minecraft:emerald"}]},
                   {"id": "confirm", "objective": {"en": "Continue"}, "complete_when": {"trigger": "confirm"},
                    "solution": [{"type": "client_report", "trigger": "confirm"}]}
                 ]}
                """);
        Tutorials.begin(player, def.id(), "command");

        Tutorials.Rewind restart = Tutorials.restart(player);

        helper.assertTrue(restart == Tutorials.Rewind.DONE, "restarted, got " + restart);
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.step().id()).orElse("").equals("confirm"), "the held emerald passes both steps again");
        List<String> reported = eventsOf(helper, player).stream().filter(e -> e.type().equals(TutorialEvent.STEP_DONE)).map(e -> e.fields().get("step")).toList();
        helper.assertTrue(reported.equals(List.of("hold", "keep")), "each passed step reported once, got " + reported);
        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void flushingSendsTheEventsAndEmptiesTheOutbox(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "sender");
        TutorialDef def = TutorialEngineGameTests.worldTutorial(helper, "arffornia_test:tele_flush");
        Tutorials.begin(player, def.id(), "card");
        Tutorials.leave(player, TutorialHooks.LeaveReason.DISCONNECT);

        TutorialTelemetry.flush(helper.getLevel().getServer());

        helper.succeedWhen(() -> {
            helper.assertTrue(eventsOf(helper, player).isEmpty(), "the outbox still holds events");
            InMemoryTutorialTelemetryClient website = (InMemoryTutorialTelemetryClient) TutorialTelemetry.client();
            helper.assertTrue(website.received().stream().anyMatch(e -> e.player().equals(player.getUUID()) && e.type().equals(TutorialEvent.LEFT)), "the website got the left event");
        });
    }
}
