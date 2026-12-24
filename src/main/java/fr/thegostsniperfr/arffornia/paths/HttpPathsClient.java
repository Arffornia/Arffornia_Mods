package fr.thegostsniperfr.arffornia.paths;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import fr.thegostsniperfr.arffornia.shop.HttpRewardsClient;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import fr.thegostsniperfr.arffornia.shop.RewardsClient;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

public final class HttpPathsClient implements PathsClient {
    private final ApiHttp http;
    private final Logger logger;

    private static final long CATALOGUE_NS = TimeUnit.MINUTES.toNanos(10);

    private volatile Catalogue catalogue;
    private final RewardsClient rewards;

    private record Catalogue(JsonObject json, long at) {
    }

    public HttpPathsClient(ApiHttp http, Logger logger) {
        this.http = http;
        this.logger = logger;
        this.rewards = new HttpRewardsClient(http, logger);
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
        Map<String, Offer> offers = new HashMap<>();
        for (JsonElement element : catalogue.getAsJsonArray("paths")) {
            JsonObject path = element.getAsJsonObject();
            List<Map<String, String>> levelNames = path.getAsJsonArray("levels").asList().stream().map(level -> texts(level.getAsJsonObject().get("name"))).toList();
            List<KitItem> kit = path.getAsJsonArray("levels").get(0).getAsJsonObject().getAsJsonArray("contents").asList().stream()
                    .map(RewardEntry::parse).filter(RewardEntry.Item.class::isInstance).map(RewardEntry.Item.class::cast)
                    .map(item -> new KitItem(item.item(), item.count())).toList();
            offers.put(path.get("key").getAsString(), new Offer(kit, levelNames));
        }
        return new Meeting(PathState.parse(state), Map.copyOf(offers));
    }

    private static Map<String, String> texts(@Nullable JsonElement name) {
        Map<String, String> texts = new HashMap<>();
        if (name != null && name.isJsonObject()) {
            name.getAsJsonObject().entrySet().forEach(entry -> texts.put(entry.getKey(), entry.getValue().getAsString()));
        }
        return Map.copyOf(texts);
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

    @Override
    public CompletableFuture<Optional<QuestsAnswer>> quests(@Nullable String since) {
        String route = since == null ? "/paths/quests" : "/paths/quests?since=" + URLEncoder.encode(since, StandardCharsets.UTF_8);
        return http.sendAuthenticated(http.authGet(route)).thenApply(response -> {
            if (response == null || !ApiHttp.isSuccess(response.statusCode())) {
                logger.warn("Reading the quests failed with status {}", response == null ? "no token" : response.statusCode());
                return Optional.<QuestsAnswer>empty();
            }
            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            boolean unchanged = json.has("unchanged") && json.get("unchanged").getAsBoolean();
            return Optional.of(new QuestsAnswer(unchanged ? null : response.body()));
        }).exceptionally(error -> {
            logger.warn("Reading the quests failed: {}", error.getMessage());
            return Optional.empty();
        });
    }

    @Override
    public CompletableFuture<Answer> questDone(UUID player, String path, String quest, String idempotencyKey) {
        JsonObject body = new JsonObject();
        body.addProperty("path", path);
        body.addProperty("quest", quest);
        body.addProperty("idempotency_key", idempotencyKey);
        return report(http.jsonPost(playerPaths(player) + "/xp", http.gson().toJson(body)), "quest " + quest)
                .thenApply(Report::answer);
    }

    /** The website queues the tour's items as a reward too: it is claimed here, or the player would get them twice. */
    @Override
    public CompletableFuture<Answer> tourDone(UUID player) {
        return report(http.jsonPost(playerPaths(player) + "/tutorial", "{}"), "tour").thenCompose(report -> {
            if (report.answer().verdict() != Verdict.SETTLED) {
                return CompletableFuture.completedFuture(report.answer());
            }
            return rewards.claim(report.body().get("reward_id").getAsLong(), player, "tour-" + player)
                    .thenApply(claim -> claim instanceof RewardsClient.ClaimResult.Failed ? Answer.of(Verdict.RETRY) : report.answer());
        }).exceptionally(error -> {
            logger.error("Reporting the tour failed: {}", error.getMessage());
            return Answer.of(Verdict.RETRY);
        });
    }

    private record Report(Answer answer, JsonObject body) {
    }

    private CompletableFuture<Report> report(Function<String, HttpRequest> request, String what) {
        return http.sendAuthenticated(request).thenApply(response -> read(response, what)).exceptionally(error -> {
            logger.warn("Reporting the {} failed, it will be sent again: {}", what, error.getMessage());
            return new Report(Answer.of(Verdict.RETRY), new JsonObject());
        });
    }

    private Report read(@Nullable HttpResponse<String> response, String what) {
        int status = response == null ? 0 : response.statusCode();
        JsonObject body = response == null ? new JsonObject() : object(response.body());
        if (ApiHttp.isSuccess(status)) {
            return new Report(new Answer(Verdict.SETTLED, PathState.parse(body)), body);
        }
        String code = body.has("code") ? body.get("code").getAsString() : "";
        Verdict verdict = switch (status) {
            case 409 -> "not_active".equals(code) ? Verdict.NOT_ACTIVE : Verdict.RETRY;
            case 404 -> "unknown_quest".equals(code) ? Verdict.UNKNOWN_QUEST : Verdict.RETRY;
            case 422 -> Verdict.REFUSED;
            default -> Verdict.RETRY;
        };
        logger.warn("Reporting the {} answered {} {}: {}", what, response == null ? "no token" : status, code, verdict);
        return new Report(Answer.of(verdict), body);
    }

    /** An error page is not always JSON. */
    private static JsonObject object(String body) {
        try {
            JsonElement json = JsonParser.parseString(body);
            return json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException e) {
            return new JsonObject();
        }
    }
}
