package fr.thegostsniperfr.arffornia.tutorial.telemetry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.slf4j.Logger;

import java.net.http.HttpRequest;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** {@link TutorialTelemetryClient} over {@code POST /api/tutorial/events} (role {@code progression_editor}). */
public final class HttpTutorialTelemetryClient implements TutorialTelemetryClient {
    private static final Set<String> NUMBERS = Set.of("version", "step_index", "seconds", "party_size");

    private final ApiHttp http;
    private final Logger logger;

    public HttpTutorialTelemetryClient(ApiHttp http, Logger logger) {
        this.http = http;
        this.logger = logger;
    }

    static JsonObject toJson(TutorialEvent event) {
        JsonObject json = new JsonObject();
        json.addProperty("id", event.id().toString());
        json.addProperty("player_uuid", event.player().toString().replace("-", ""));
        json.addProperty("event", event.type());
        // Never ahead of now: the website refuses event times in the future (clock skew).
        json.addProperty("occurred_at", Instant.ofEpochMilli(Math.min(event.occurredAt(), System.currentTimeMillis())).toString());
        event.fields().forEach((key, value) -> {
            if (NUMBERS.contains(key)) {
                json.addProperty(key, Long.parseLong(value));
            } else {
                json.addProperty(key, value);
            }
        });
        return json;
    }

    @Override
    public CompletableFuture<Optional<Set<UUID>>> send(List<TutorialEvent> events) {
        JsonArray list = new JsonArray();
        events.forEach(event -> list.add(toJson(event)));
        JsonObject body = new JsonObject();
        body.add("events", list);
        return http.sendAuthenticated(bearer -> http.request("/tutorial/events")
                        .header("Authorization", "Bearer " + bearer)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                        .build())
                .thenApply(response -> {
                    if (response != null && response.statusCode() == 422) {
                        // A batch the website refuses as invalid would be refused forever: settle it so it is dropped.
                        logger.error("Tutorials: the website refused an event batch as invalid, dropping it: {}", response.body());
                        return Optional.of(events.stream().map(TutorialEvent::id).collect(Collectors.toSet()));
                    }
                    if (response == null || !ApiHttp.isSuccess(response.statusCode())) {
                        logger.warn("Tutorials: events answered {}", response == null ? "no token" : response.statusCode());
                        return Optional.<Set<UUID>>empty();
                    }
                    try {
                        Set<UUID> accepted = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("accepted").asList().stream()
                                .map(JsonElement::getAsString).map(UUID::fromString).collect(Collectors.toSet());
                        return Optional.of(accepted);
                    } catch (RuntimeException e) {
                        logger.error("Tutorials: events returned a malformed body");
                        return Optional.<Set<UUID>>empty();
                    }
                })
                .exceptionally(ex -> {
                    logger.warn("Tutorials: events failed: {}", ex.getMessage());
                    return Optional.empty();
                });
    }
}
