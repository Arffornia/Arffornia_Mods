package fr.thegostsniperfr.arffornia.contract;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.jetbrains.annotations.Nullable;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class HttpContractsClient implements ContractsClient {
    private static final long MAX_RETRY_AFTER_S = 3600;

    private final ApiHttp http;
    private final BiFunction<UUID, String, CompletableFuture<Boolean>> ensurePlayer;

    public HttpContractsClient(ApiHttp http, BiFunction<UUID, String, CompletableFuture<Boolean>> ensurePlayer) {
        this.http = http;
        this.ensurePlayer = ensurePlayer;
    }

    @Override
    public CompletableFuture<Answer> current() {
        return ask(http.authGet("/contracts/current"));
    }

    @Override
    public CompletableFuture<Answer> deliver(Delivery delivery) {
        JsonObject share = new JsonObject();
        share.addProperty("id", delivery.id().toString());
        share.addProperty("contract_id", delivery.contract());
        share.addProperty("player_uuid", delivery.player().toString().replace("-", ""));
        share.addProperty("crates", 1);
        share.addProperty("occurred_at", delivery.finishedAt());
        JsonArray deliveries = new JsonArray();
        deliveries.add(share);
        JsonObject body = new JsonObject();
        body.add("deliveries", deliveries);
        return ask(http.jsonPost("/contracts/deliveries", http.gson().toJson(body)));
    }

    @Override
    public CompletableFuture<Boolean> ensurePlayer(UUID player, String name) {
        return ensurePlayer.apply(player, name).exceptionally(error -> false);
    }

    private CompletableFuture<Answer> ask(Function<String, HttpRequest> request) {
        return http.sendAuthenticated(request).thenApply(HttpContractsClient::read).exceptionally(error -> Answer.failed(String.valueOf(error.getMessage())));
    }

    private static Answer read(@Nullable HttpResponse<String> response) {
        if (response == null) {
            return Answer.failed("no token");
        }
        int status = response.statusCode();
        if (ApiHttp.isSuccess(status)) {
            return Answer.ok(JsonParser.parseString(response.body()).getAsJsonObject());
        }
        return new Answer(switch (status) {
            // Also a website from before the contracts.
            case 404 -> Status.OFF;
            case 422 -> Status.REFUSED;
            default -> Status.FAILED;
        }, new JsonObject(), retryAfterMs(response), "status " + status);
    }

    private static long retryAfterMs(HttpResponse<String> response) {
        String seconds = response.headers().firstValue("Retry-After").orElse("");
        return seconds.matches("\\d{1,9}") ? Math.min(MAX_RETRY_AFTER_S, Long.parseLong(seconds)) * 1000 : 0;
    }
}
