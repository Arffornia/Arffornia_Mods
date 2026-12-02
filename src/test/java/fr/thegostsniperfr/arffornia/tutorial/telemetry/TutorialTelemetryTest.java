package fr.thegostsniperfr.arffornia.tutorial.telemetry;

import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorialTelemetryTest {
    private static final UUID PLAYER = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    @Test
    void anEventIsSentWithNumbersAsNumbersAndTheUuidWithoutDashes() {
        TutorialEvent event = new TutorialEvent(UUID.randomUUID(), PLAYER, TutorialEvent.STEP_DONE, 1_000L,
                Map.of("tutorial", "arffornia:new_player", "step", "pick", "step_index", "2", "seconds", "41", "outcome", "done"));

        JsonObject json = HttpTutorialTelemetryClient.toJson(event);

        assertEquals("123e4567e89b12d3a456426614174000", json.get("player_uuid").getAsString());
        assertEquals(41, json.get("seconds").getAsInt());
        assertTrue(json.get("seconds").getAsJsonPrimitive().isNumber());
        assertTrue(json.get("step_index").getAsJsonPrimitive().isNumber());
        assertEquals("done", json.get("outcome").getAsString());
    }

    @Test
    void anEventNeverCarriesAnythingButTheRecordedFields() {
        TutorialEvent event = new TutorialEvent(UUID.randomUUID(), PLAYER, TutorialEvent.LEFT, 1_000L,
                Map.of("tutorial", "arffornia:new_player", "step", "pick", "step_index", "2", "reason", "leave"));

        Set<String> keys = HttpTutorialTelemetryClient.toJson(event).keySet();

        assertEquals(Set.of("id", "player_uuid", "event", "occurred_at", "tutorial", "step", "step_index", "reason"), keys);
    }

    @Test
    void settledEventsLeaveTheOutboxAndOthersStay() {
        TutorialEventOutbox outbox = new TutorialEventOutbox();
        outbox.add(PLAYER, TutorialEvent.STARTED, 10_000L, Map.of("tutorial", "arffornia:new_player"));
        outbox.add(PLAYER, TutorialEvent.COMPLETED, 10_000L, Map.of("tutorial", "arffornia:new_player"));
        UUID first = outbox.oldest(1).getFirst().id();

        outbox.settle(Set.of(first), 11_000L);

        assertEquals(1, outbox.pending());
        assertEquals(TutorialEvent.COMPLETED, outbox.oldest(1).getFirst().type());
    }

    @Test
    void eventsTheWebsiteNeverTookForTwoWeeksAreDropped() {
        TutorialEventOutbox outbox = new TutorialEventOutbox();
        outbox.add(PLAYER, TutorialEvent.STARTED, 0L, Map.of());

        outbox.settle(Set.of(), TutorialEventOutbox.MAX_AGE_MS + 1);

        assertEquals(0, outbox.pending());
    }

    @Test
    void theOutboxKeepsTheNewestEventsWhenItOverflows() {
        TutorialEventOutbox outbox = new TutorialEventOutbox();
        for (int i = 0; i <= TutorialEventOutbox.MAX_EVENTS; i++) {
            outbox.add(PLAYER, TutorialEvent.STARTED, i, Map.of("version", Integer.toString(i)));
        }

        assertEquals(TutorialEventOutbox.MAX_EVENTS, outbox.pending());
        assertEquals("1", outbox.oldest(1).getFirst().fields().get("version"));
    }

    @Test
    void theOutboxSurvivesASaveAndLoad() {
        TutorialEventOutbox outbox = new TutorialEventOutbox();
        outbox.add(PLAYER, TutorialEvent.LEFT, 5L, Map.of("reason", "disconnect"));

        TutorialEventOutbox loaded = TutorialEventOutbox.load(outbox.save(new CompoundTag(), null), null);

        assertEquals(outbox.oldest(1), loaded.oldest(1));
    }
}
