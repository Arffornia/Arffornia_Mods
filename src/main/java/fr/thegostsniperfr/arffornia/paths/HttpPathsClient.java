package fr.thegostsniperfr.arffornia.paths;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class HttpPathsClient implements PathsClient {
    private final ApiHttp http;
    private final Logger logger;

    private static final long CATALOGUE_NS = TimeUnit.MINUTES.toNanos(10);

    private volatile Catalogue catalogue;

    private record Catalogue(JsonObject json, long at) {
    }

    public HttpPathsClient(ApiHttp http, Logger logger) {
        this.http = http;
        this.logger = logger;
    }

    private static String playerPaths(UUID player) {
        return "/players/" + player.toString().replace("-", "") + "/paths";
    }

    @Override
    public CompletableFuture<Meeting> meet(UUID player) {
        CompletableFuture<JsonObject> catalogue = catalogue();
        CompletableFuture<JsonObject> state = http.getJsonAsService(playerPaths(player), JsonObject.class, "player paths", null);
        return catalogue.thenCombine(state, HttpPathsClient::meeting).exceptionally(error -> {
            logger.error("Reading the paths failed: {}", error.getMessage());
            return null;
        });
    }

    /** The paths are the same for every player and change with a website release, not while a player reads them. */
    private CompletableFuture<JsonObject> catalogue() {
        Catalogue known = catalogue;
        if (known != null && System.nanoTime() - known.at() < CATALOGUE_NS) {
            return CompletableFuture.completedFuture(known.json());
        }
        return http.<JsonObject>getJsonAsService("/paths", JsonObject.class, "paths", null).thenApply(json -> {
            if (json != null && json.has("paths")) {
                catalogue = new Catalogue(json, System.nanoTime());
            }
            return json;
        });
    }

    private static Meeting meeting(JsonObject catalogue, JsonObject state) {
        if (catalogue == null || state == null) {
            return null;
        }
        Map<String, List<KitItem>> kits = new HashMap<>();
        for (JsonElement element : catalogue.getAsJsonArray("paths")) {
            JsonObject path = element.getAsJsonObject();
            List<KitItem> kit = path.getAsJsonArray("levels").get(0).getAsJsonObject().getAsJsonArray("contents").asList().stream()
                    .map(RewardEntry::parse).filter(RewardEntry.Item.class::isInstance).map(RewardEntry.Item.class::cast)
                    .map(item -> new KitItem(item.item(), item.count())).toList();
            kits.put(path.get("key").getAsString(), kit);
        }
        JsonElement active = state.get("active_path");
        return new Meeting(active == null || active.isJsonNull() ? null : active.getAsString(), Map.copyOf(kits));
    }

    @Override
    public CompletableFuture<Choice> choose(UUID player, String path) {
        JsonObject body = new JsonObject();
        body.addProperty("path", path);
        return http.sendAuthenticated(http.jsonPost(playerPaths(player) + "/active", http.gson().toJson(body)))
                .thenApply(response -> {
                    if (response != null && ApiHttp.isSuccess(response.statusCode())) {
                        return Choice.CHOSEN;
                    }
                    if (response != null && response.statusCode() == 409) {
                        return Choice.TOO_SOON;
                    }
                    logger.error("Choosing a path failed with status {}", response == null ? "no token" : response.statusCode());
                    return Choice.FAILED;
                })
                .exceptionally(error -> {
                    logger.error("Choosing a path failed: {}", error.getMessage());
                    return Choice.FAILED;
                });
    }
}
