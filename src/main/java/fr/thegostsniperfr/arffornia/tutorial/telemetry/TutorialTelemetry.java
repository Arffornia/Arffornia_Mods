package fr.thegostsniperfr.arffornia.tutorial.telemetry;

import fr.thegostsniperfr.arffornia.metrics.ArfforniaMetrics;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStep;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * The funnel of spec 023: metrics without any player id, and events with it through the outbox. It records which step
 * a player reached, how long each took and where they quit, and nothing else.
 */
public final class TutorialTelemetry implements TutorialHooks {
    public static final TutorialTelemetry INSTANCE = new TutorialTelemetry();

    private static final int FLUSH_TICKS = 20 * 20;
    private static final int BATCH = 200;

    @Nullable
    private static MinecraftServer server;
    private static TutorialTelemetryClient client = new InMemoryTutorialTelemetryClient();
    private static boolean flushing;
    private static long ticks;

    /** Steps already counted per session: a restart or a step back replays them, and only the first report of a step stands. */
    private final Map<TutorialSession, Set<String>> reportedSteps = new WeakHashMap<>();

    private TutorialTelemetry() {
    }

    public static void start(MinecraftServer started, TutorialTelemetryClient websiteClient) {
        server = started;
        client = websiteClient;
        ticks = 0;
        flushing = false;
        ArfforniaMetrics.gauge(ArfforniaMetrics.TUTORIAL_OUTBOX_PENDING, () -> TutorialEventOutbox.get(started).pending());
    }

    public static void stop() {
        server = null;
        ArfforniaMetrics.removeGauge(ArfforniaMetrics.TUTORIAL_OUTBOX_PENDING);
    }

    public static TutorialTelemetryClient client() {
        return client;
    }

    public static void tick(MinecraftServer current) {
        if (++ticks % FLUSH_TICKS == 0) {
            flush(current);
        }
    }

    public static void flush(MinecraftServer current) {
        TutorialEventOutbox outbox = TutorialEventOutbox.get(current);
        List<TutorialEvent> batch = outbox.oldest(BATCH);
        if (flushing || batch.isEmpty()) {
            return;
        }
        flushing = true;
        client.send(batch).thenAcceptAsync(settled -> {
            flushing = false;
            settled.ifPresent(ids -> outbox.settle(ids, System.currentTimeMillis()));
        }, current);
    }

    // ------------------------------------------------------------------ what the engine reports

    @Override
    public void started(TutorialSession session, ServerPlayer player, boolean resumed) {
        TutorialDef def = session.def();
        ArfforniaMetrics.increment(ArfforniaMetrics.TUTORIAL_STARTED, "tutorial", def.key(), "entry", session.entry());
        Map<String, String> fields = base(def);
        fields.put("entry", session.entry());
        fields.put("party_size", Integer.toString(session.partySize()));
        record(player.getUUID(), TutorialEvent.STARTED, fields);
    }

    @Override
    public void stepDone(TutorialSession session, TutorialStep step, boolean skipped, long millis) {
        if (!reportedSteps.computeIfAbsent(session, s -> new HashSet<>()).add(step.id())) {
            return;
        }
        TutorialDef def = session.def();
        String outcome = skipped ? "skipped" : "done";
        long seconds = Math.round(millis / 1000.0);
        ArfforniaMetrics.increment(ArfforniaMetrics.TUTORIAL_STEPS, "tutorial", def.key(), "step", step.id(), "outcome", outcome);
        ArfforniaMetrics.observe(ArfforniaMetrics.TUTORIAL_STEP_SECONDS, millis / 1000.0, "tutorial", def.key(), "step", step.id(), "outcome", outcome);
        Map<String, String> fields = step(def, step.id());
        fields.put("seconds", Long.toString(seconds));
        fields.put("outcome", outcome);
        for (UUID member : session.memberIds()) {
            record(member, TutorialEvent.STEP_DONE, fields);
        }
    }

    @Override
    public void left(TutorialDef def, ServerPlayer player, String stepId, LeaveReason reason) {
        // A server stop or a switch to another tutorial is not the player giving up on this one.
        String why = switch (reason) {
            case LEAVE -> "leave";
            case DISCONNECT -> "disconnect";
            case SKIP_TUTORIAL -> "skip_tutorial";
            case SERVER_STOP, REPLACED -> null;
        };
        if (why == null) {
            return;
        }
        ArfforniaMetrics.increment(ArfforniaMetrics.TUTORIAL_LEFT, "tutorial", def.key(), "step", stepId, "reason", why);
        Map<String, String> fields = step(def, stepId);
        fields.put("reason", why);
        record(player.getUUID(), TutorialEvent.LEFT, fields);
    }

    @Override
    public void completed(TutorialSession session, ServerPlayer player, long millis) {
        TutorialDef def = session.def();
        ArfforniaMetrics.increment(ArfforniaMetrics.TUTORIAL_COMPLETED, "tutorial", def.key());
        Map<String, String> fields = base(def);
        fields.put("seconds", Long.toString(Math.round(millis / 1000.0)));
        record(player.getUUID(), TutorialEvent.COMPLETED, fields);
    }

    @Override
    public void tipShown(ServerPlayer player, TutorialDef def, TutorialStep tip) {
        ArfforniaMetrics.increment(ArfforniaMetrics.TUTORIAL_TIPS, "tip", def.key() + "/" + tip.id());
        Map<String, String> fields = base(def);
        fields.put("step", tip.id());
        fields.put("category", tip.category());
        record(player.getUUID(), TutorialEvent.TIP_SHOWN, fields);
    }

    /** From the welcome card: {@code button} is the choice made, or {@code closed}. */
    public static void welcomeChoice(ServerPlayer player, String button) {
        record(player.getUUID(), TutorialEvent.WELCOME_CHOICE, Map.of("detail", button));
    }

    public static void tipCategoryChanged(ServerPlayer player, String category, boolean enabled) {
        record(player.getUUID(), TutorialEvent.TIP_CATEGORY_CHANGED, Map.of("category", category, "outcome", enabled ? "on" : "off"));
    }

    private static Map<String, String> base(TutorialDef def) {
        Map<String, String> fields = new HashMap<>();
        fields.put("tutorial", def.key());
        fields.put("version", Integer.toString(def.version()));
        return fields;
    }

    private static Map<String, String> step(TutorialDef def, String stepId) {
        Map<String, String> fields = base(def);
        fields.put("step", stepId);
        fields.put("step_index", Integer.toString(Math.max(0, def.indexOf(stepId))));
        return fields;
    }

    private static void record(UUID player, String type, Map<String, String> fields) {
        if (server != null) {
            TutorialEventOutbox.get(server).add(player, type, System.currentTimeMillis(), fields);
        }
    }
}
