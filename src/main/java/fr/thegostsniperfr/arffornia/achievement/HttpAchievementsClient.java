package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** {@link AchievementsClient} over the website's {@code /api/achievements/*} routes (role {@code progression_editor}). */
public final class HttpAchievementsClient implements AchievementsClient {
    private final ApiHttp http;
    private final Logger logger;

    public HttpAchievementsClient(ApiHttp http, Logger logger) {
        this.http = http;
        this.logger = logger;
    }

    static String compact(UUID uuid) {
        return uuid.toString().replace("-", "");
    }

    static UUID uuid(String compact) {
        return UUID.fromString(compact.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
    }

    private CompletableFuture<Optional<JsonObject>> call(Function<String, HttpRequest> request, String what) {
        return http.sendAuthenticated(request)
                .thenApply(response -> body(response, what))
                .exceptionally(ex -> {
                    logger.warn("Achievements: {} failed: {}", what, ex.getMessage());
                    return Optional.empty();
                });
    }

    private Optional<JsonObject> body(@Nullable HttpResponse<String> response, String what) {
        if (response == null || !ApiHttp.isSuccess(response.statusCode())) {
            logger.warn("Achievements: {} answered {}", what, response == null ? "no token" : response.statusCode());
            return Optional.empty();
        }
        try {
            return Optional.of(JsonParser.parseString(response.body()).getAsJsonObject());
        } catch (RuntimeException e) {
            logger.error("Achievements: {} returned a malformed body", what);
            return Optional.empty();
        }
    }

    private Function<String, HttpRequest> post(String path, JsonElement body) {
        return bearer -> http.request(path)
                .header("Authorization", "Bearer " + bearer)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
    }

    @Override
    public CompletableFuture<Optional<CatalogueAnswer>> catalogue(int since) {
        String path = since >= 0 ? "/achievements/catalogue?since=" + since : "/achievements/catalogue";
        return call(http.authGet(path), "catalogue").thenApply(body -> body.map(json -> {
            int version = json.get("version").getAsInt();
            boolean unchanged = json.has("unchanged") && json.get("unchanged").getAsBoolean();
            return new CatalogueAnswer(version, unchanged ? null : json.toString());
        }));
    }

    @Override
    public CompletableFuture<Optional<List<UnlockResult>>> unlocks(List<Unlock> unlocks) {
        JsonArray list = new JsonArray();
        for (Unlock unlock : unlocks) {
            JsonObject item = new JsonObject();
            item.addProperty("player_uuid", compact(unlock.player()));
            item.addProperty("achievement_id", unlock.achievementId());
            item.addProperty("level", unlock.level());
            item.addProperty("occurred_at", Instant.ofEpochMilli(unlock.occurredAt()).toString());
            unlock.teamId().ifPresent(team -> item.addProperty("team_id", team));
            item.addProperty("toasted", unlock.toasted());
            list.add(item);
        }
        JsonObject body = new JsonObject();
        body.add("unlocks", list);
        return call(post("/achievements/unlocks", body), "unlocks").thenApply(answer -> answer.map(json -> {
            List<UnlockResult> results = new ArrayList<>();
            for (JsonElement element : json.getAsJsonArray("results")) {
                JsonObject r = element.getAsJsonObject();
                results.add(new UnlockResult(uuid(r.get("player_uuid").getAsString()), r.get("achievement_id").getAsString(), r.get("level").getAsInt(),
                        r.get("status").getAsString(), r.has("reason") ? r.get("reason").getAsString() : ""));
            }
            return results;
        }));
    }

    @Override
    public CompletableFuture<Boolean> progress(List<Progress> progress) {
        JsonArray list = new JsonArray();
        for (Progress p : progress) {
            JsonObject item = new JsonObject();
            item.addProperty("player_uuid", compact(p.player()));
            item.addProperty("achievement_id", p.achievementId());
            item.addProperty("value", p.value());
            list.add(item);
        }
        JsonObject body = new JsonObject();
        body.add("progress", list);
        return call(post("/achievements/progress", body), "progress").thenApply(Optional::isPresent);
    }

    @Override
    public CompletableFuture<Optional<List<Notice>>> notices(UUID player) {
        return call(http.authGet("/achievements/notices/" + compact(player)), "notices").thenApply(answer -> answer.map(json -> {
            List<Notice> notices = new ArrayList<>();
            for (JsonElement element : json.getAsJsonArray("notices")) {
                JsonObject n = element.getAsJsonObject();
                Map<String, String> name = new HashMap<>();
                if (n.has("name") && n.get("name").isJsonObject()) {
                    n.getAsJsonObject("name").entrySet().forEach(e -> name.put(e.getKey(), e.getValue().getAsString()));
                }
                notices.add(new Notice(n.get("id").getAsLong(), n.get("achievement_id").getAsString(), n.get("level").getAsInt(),
                        n.get("source").getAsString(), epochMillis(n.get("unlocked_at").getAsString()), Map.copyOf(name),
                        n.has("tier") && !n.get("tier").isJsonNull() ? n.get("tier").getAsString() : "bronze",
                        n.has("announce") ? n.get("announce").getAsString() : "none"));
            }
            return notices;
        }));
    }

    @Override
    public CompletableFuture<Boolean> acknowledge(UUID player, List<Long> ids) {
        JsonObject body = new JsonObject();
        JsonArray list = new JsonArray();
        ids.forEach(list::add);
        body.add("ids", list);
        return call(post("/achievements/notices/" + compact(player) + "/ack", body), "acknowledge").thenApply(Optional::isPresent);
    }

    @Override
    public CompletableFuture<Optional<PlayerRecord>> record(UUID player) {
        return call(http.authGet("/achievements/players/" + compact(player)), "record").thenApply(answer -> answer.map(json -> {
            Map<String, Long> unlocks = new HashMap<>();
            for (JsonElement element : json.getAsJsonArray("unlocks")) {
                JsonObject u = element.getAsJsonObject();
                unlocks.put(AchievementState.key(u.get("achievement_id").getAsString(), u.get("level").getAsInt()), epochMillis(u.get("unlocked_at").getAsString()));
            }
            Map<String, Long> progress = new HashMap<>();
            if (json.has("progress") && json.get("progress").isJsonObject()) {
                json.getAsJsonObject("progress").entrySet().forEach(e -> progress.put(e.getKey(), e.getValue().getAsLong()));
            }
            return new PlayerRecord(Map.copyOf(unlocks), Map.copyOf(progress), json.get("score").getAsInt(),
                    !json.has("show_badges") || json.get("show_badges").getAsBoolean());
        }));
    }

    @Override
    public CompletableFuture<Optional<Integer>> admin(boolean grant, UUID player, String achievementId, int level, String actor, String reason) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compact(player));
        body.addProperty("achievement_id", achievementId);
        body.addProperty("level", level);
        body.addProperty("actor", actor);
        body.addProperty("reason", reason);
        String path = grant ? "/achievements/admin/grant" : "/achievements/admin/revoke";
        return call(post(path, body), grant ? "grant" : "revoke").thenApply(answer -> answer.map(json -> grant
                ? json.get("granted").getAsInt()
                : json.get("revoked").getAsBoolean() ? 1 : 0));
    }

    static long epochMillis(String iso) {
        return OffsetDateTime.parse(iso).toInstant().toEpochMilli();
    }
}
