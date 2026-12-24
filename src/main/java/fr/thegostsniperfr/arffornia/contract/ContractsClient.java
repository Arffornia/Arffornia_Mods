package fr.thegostsniperfr.arffornia.contract;

import com.google.gson.JsonObject;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** The website's contract endpoints (Arffornia_Website docs/api/contracts.md). Futures never complete exceptionally. */
public interface ContractsClient {
    /** {@code OFF}: the website has no contracts. {@code REFUSED}: it will never take this delivery. {@code FAILED}: ask again later. */
    enum Status { OK, OFF, REFUSED, FAILED }

    /** {@code body} is empty unless {@code OK}; {@code trouble} says what went wrong, for the logs. */
    record Answer(Status status, JsonObject body, long retryAfterMs, String trouble) {
        static Answer ok(JsonObject body) {
            return new Answer(Status.OK, body, 0, "");
        }

        static Answer failed(String trouble) {
            return new Answer(Status.FAILED, new JsonObject(), 0, trouble);
        }
    }

    /** One finished share. */
    record Delivery(UUID id, long contract, UUID player, long finishedAt) {
    }

    CompletableFuture<Answer> current();

    CompletableFuture<Answer> deliver(Delivery delivery);

    /** Makes the website know a player it answered {@code unknown_player} for. */
    CompletableFuture<Boolean> ensurePlayer(UUID player, String name);
}
