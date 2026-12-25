package fr.thegostsniperfr.arffornia.api.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.config.ServerSecretsConfig;
import org.jetbrains.annotations.Nullable;

import java.net.http.HttpRequest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

import static fr.thegostsniperfr.arffornia.config.ApiConfig.*;

/**
 * Service class for handling all HTTP requests to the Arffornia web backend.
 */
public class ArfforniaApiService {
    private static final ArfforniaApiService INSTANCE = new ArfforniaApiService();

    private final ApiHttp http;
    private final Gson gson;

    private ArfforniaApiService() {
        this(new ApiHttp(Arffornia.LOGGER, () -> API_BASE_URL.get(), ServerSecretsConfig::apiClientId, ServerSecretsConfig::apiClientSecret));
    }

    ArfforniaApiService(ApiHttp http) {
        this.http = http;
        this.gson = http.gson();
    }

    public static ArfforniaApiService getInstance() {
        return INSTANCE;
    }

    public ApiHttp http() {
        return http;
    }

    private static String compactUuid(UUID uuid) {
        return uuid.toString().replace("-", "");
    }

    /**
     * Fetches the active progression ID for a specific player.
     *
     * @param playerUuid The UUID of the player.
     * @return A CompletableFuture containing the player's data including active progression ID, or null on failure.
     */
    public CompletableFuture<ArfforniaApiDtos.PlayerData> fetchPlayerData(String playerUuid) {
        return http.getJsonAsService("/profile/uuid/" + playerUuid, ArfforniaApiDtos.PlayerData.class, "player " + playerUuid, null);
    }

    /**
     * Fetches progression data, including the current target milestone.
     *
     * @param progressionId The ID of the progression.
     * @return A CompletableFuture containing the progression data, or null on failure.
     */
    public CompletableFuture<ArfforniaApiDtos.ProgressionData> fetchProgressionData(long progressionId) {
        return http.getJsonAsService("/progression/" + progressionId, ArfforniaApiDtos.ProgressionData.class, "progression " + progressionId, null);
    }

    /** Keyed state of spec 017, read as the game server so private progressions are visible; null on failure. */
    public CompletableFuture<ArfforniaApiDtos.ProgressionState> fetchProgressionState(long progressionId) {
        return http.getJsonAsService("/progressions/" + progressionId + "/state", ArfforniaApiDtos.ProgressionState.class,
                "progression state " + progressionId, null);
    }

    /** The published model; a matching {@code etag} answers 304 without a body. */
    public CompletableFuture<ArfforniaApiDtos.ModelReply> fetchProgressionModel(@Nullable String etag) {
        Supplier<HttpRequest.Builder> request = () -> etag == null ? http.request("/progression/model").GET()
                : http.request("/progression/model").GET().header("If-None-Match", "\"" + etag + "\"");
        return http.sendAuthenticated(bearer -> request.get().header("Authorization", "Bearer " + bearer).build())
                .thenCompose(response -> response != null ? CompletableFuture.completedFuture(response) : http.send(request.get().build()))
                .thenApply(response -> {
                    String answeredEtag = response.headers().firstValue("ETag").map(tag -> tag.replaceFirst("^W/", "").replace("\"", "")).orElse(null);
                    if (response.statusCode() != 200) {
                        if (response.statusCode() != 304) {
                            Arffornia.LOGGER.warn("API GET /progression/model answered {}", response.statusCode());
                        }
                        return new ArfforniaApiDtos.ModelReply(response.statusCode(), answeredEtag, null);
                    }
                    try {
                        return new ArfforniaApiDtos.ModelReply(200, answeredEtag, gson.fromJson(response.body(), ArfforniaApiDtos.ModelDocument.class));
                    } catch (RuntimeException e) {
                        Arffornia.LOGGER.error("API GET /progression/model returned invalid JSON: {}", e.getMessage());
                        return new ArfforniaApiDtos.ModelReply(0, null, null);
                    }
                })
                .exceptionally(ex -> {
                    Arffornia.LOGGER.warn("API GET /progression/model failed: {}", ex.getMessage());
                    return new ArfforniaApiDtos.ModelReply(0, null, null);
                });
    }

    /** Posts events to the idempotent events endpoint; the reply carries the status so the caller can decide to retry. */
    public CompletableFuture<ArfforniaApiDtos.EventsReply> sendProgressionEvents(long progressionId, List<ArfforniaApiDtos.ProgressionEvent> events) {
        JsonObject body = new JsonObject();
        body.add("events", gson.toJsonTree(events));
        String path = "/progressions/" + progressionId + "/events";
        return http.sendAuthenticated(http.jsonPost(path, gson.toJson(body)))
                .thenApply(response -> {
                    if (response == null) {
                        return ArfforniaApiDtos.EventsReply.noAnswer();
                    }
                    if (!ApiHttp.isSuccess(response.statusCode())) {
                        Arffornia.LOGGER.warn("API POST {} answered {}: {}", path, response.statusCode(), response.body());
                        return new ArfforniaApiDtos.EventsReply(response.statusCode(), null);
                    }
                    try {
                        return new ArfforniaApiDtos.EventsReply(response.statusCode(), gson.fromJson(response.body(), ArfforniaApiDtos.EventsResponse.class));
                    } catch (RuntimeException e) {
                        Arffornia.LOGGER.error("API POST {} returned invalid JSON: {}", path, e.getMessage());
                        return new ArfforniaApiDtos.EventsReply(response.statusCode(), null);
                    }
                })
                .exceptionally(ex -> {
                    Arffornia.LOGGER.warn("API POST {} failed: {}", path, ex.getMessage());
                    return ArfforniaApiDtos.EventsReply.noAnswer();
                });
    }

    /**
     * Fetches the PROGRESSION DATA for a specific player (completed milestones, target).
     *
     * @param playerUuid The UUID of the player.
     * @return A CompletableFuture containing the player's specific progress data, or null on failure.
     */
    public CompletableFuture<ArfforniaApiDtos.GraphData> fetchPlayerGraphData(String playerUuid) {
        return fetchPlayerGraphData(playerUuid, null);
    }

    /**
     * Same as {@link #fetchPlayerGraphData(String)}, asking the API for text in the player's language.
     *
     * @param minecraftLanguage the player's game language (e.g. {@code fr_fr}), or null for the API default.
     */
    public CompletableFuture<ArfforniaApiDtos.GraphData> fetchPlayerGraphData(String playerUuid, @Nullable String minecraftLanguage) {
        return http.getJsonAsService("/stages/player/get/" + playerUuid, ArfforniaApiDtos.GraphData.class, "player graph " + playerUuid,
                minecraftLanguage);
    }

    /** {@code GET /news/latest}: the newest headlines, titled in {@code minecraftLanguage} (e.g. {@code fr_fr}). */
    public CompletableFuture<ArfforniaApiDtos.NewsFeed> fetchLatestNews(@Nullable String minecraftLanguage) {
        return http.getJson("/news/latest", ArfforniaApiDtos.NewsFeed.class, "news", minecraftLanguage);
    }

    /**
     * Fetches the detailed information for a single milestone asynchronously.
     *
     * @param nodeId The ID of the node to fetch.
     * @return A CompletableFuture containing the parsed milestone details, or null on failure.
     */
    public CompletableFuture<ArfforniaApiDtos.MilestoneDetails> fetchMilestoneDetails(int nodeId) {
        return fetchMilestoneDetails(nodeId, null);
    }

    /**
     * Same as {@link #fetchMilestoneDetails(int)}, asking the API for text in the player's language.
     *
     * @param minecraftLanguage the player's game language (e.g. {@code fr_fr}), or null for the API default.
     */
    public CompletableFuture<ArfforniaApiDtos.MilestoneDetails> fetchMilestoneDetails(int nodeId, @Nullable String minecraftLanguage) {
        return http.getJsonAsService("/milestone/get/" + nodeId, ArfforniaApiDtos.MilestoneDetails.class, "milestone " + nodeId,
                minecraftLanguage);
    }

    /**
     * Sends an authenticated JSON POST and maps the outcome to a boolean (2xx = true).
     */
    private CompletableFuture<Boolean> postAndCheckSuccess(String path, JsonObject body, String actionName, @Nullable UUID playerUuid) {
        return sendAndCheckSuccess(http.jsonPost(path, gson.toJson(body)), actionName, playerUuid);
    }

    private CompletableFuture<Boolean> sendAndCheckSuccess(Function<String, HttpRequest> request, String actionName, @Nullable UUID playerUuid) {
        return http.sendAuthenticated(request)
                .thenApply(response -> {
                    if (response == null) {
                        Arffornia.LOGGER.error("API call to {} skipped for player {}: no service auth token.", actionName, playerUuid);
                        return false;
                    }
                    if (ApiHttp.isSuccess(response.statusCode())) {
                        return true;
                    }
                    if (response.statusCode() == 302) {
                        Arffornia.LOGGER.error("API call to {} failed for player {}. Status: 302 (Redirect). This often indicates an authentication or middleware issue on the web server. Ensure API routes return JSON errors, not redirects.", actionName, playerUuid);
                    } else {
                        Arffornia.LOGGER.error("API call to {} failed for player {}. Status: {}, Body: {}", actionName, playerUuid, response.statusCode(), response.body());
                    }
                    return false;
                })
                .exceptionally(ex -> {
                    Arffornia.LOGGER.error("API call to {} failed for player {} due to a network error: {}", actionName, playerUuid, ex.getMessage());
                    return false;
                });
    }

    /**
     * Tells the backend which party team the player was in at {@code observedAtMillis} (null = no party).
     * The backend ignores observations older than the last one it applied, so calls may arrive in any order.
     */
    public CompletableFuture<Boolean> syncPlayerTeam(UUID playerUuid, @Nullable UUID teamUuid, @Nullable String teamName, @Nullable UUID teamOwner, long observedAtMillis) {
        String json = TeamSyncBody.toJson(playerUuid, teamUuid, teamName, teamOwner, observedAtMillis);
        return sendAndCheckSuccess(http.jsonPut("/teams/player/sync", json), "teams/player/sync", playerUuid);
    }

    /**
     * Fetches the list of completed milestones for a player.
     *
     * @return A CompletableFuture containing the list of milestone IDs, or an empty list on failure.
     */
    public CompletableFuture<List<Integer>> listMilestones(UUID playerUuid) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compactUuid(playerUuid));

        return http.sendAuthenticated(http.jsonPost("/progression/list", gson.toJson(body)))
                .thenApply(response -> {
                    if (response != null && response.statusCode() == 200) {
                        JsonObject json = gson.fromJson(response.body(), JsonObject.class);
                        List<Integer> ids = gson.fromJson(json.get("completed_milestones"), new TypeToken<List<Integer>>() {
                        }.getType());
                        return ids != null ? ids : Collections.<Integer>emptyList();
                    }
                    Arffornia.LOGGER.error("API call to listMilestones failed. Status: {}", response != null ? response.statusCode() : "no token");
                    return Collections.<Integer>emptyList();
                })
                .exceptionally(ex -> {
                    Arffornia.LOGGER.error("Failed to execute listMilestones network request", ex);
                    return Collections.emptyList();
                });
    }

    /**
     * Removes a milestone from a player's active progression.
     */
    public CompletableFuture<Boolean> removeMilestone(UUID playerUuid, int milestoneId) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compactUuid(playerUuid));
        body.addProperty("milestone_id", milestoneId);
        return postAndCheckSuccess("/progression/remove", body, "removeMilestone", playerUuid);
    }

    /**
     * Admin account reset (staging only): {@code all} or {@code paths}, see {@code ProgressionBackend.ResetScope}.
     * A {@code paths} reset counts only when the website echoes the scope: a website without scopes ignores it and
     * resets the whole team progression, which must not be reported as a paths reset.
     */
    public CompletableFuture<Boolean> resetProgression(UUID playerUuid, String scope) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compactUuid(playerUuid));
        body.addProperty("scope", scope);
        if (!"paths".equals(scope)) {
            return postAndCheckSuccess("/progression/reset", body, "resetProgression", playerUuid);
        }
        return http.sendAuthenticated(http.jsonPost("/progression/reset", gson.toJson(body)))
                .thenApply(response -> {
                    if (response == null || !ApiHttp.isSuccess(response.statusCode())) {
                        Arffornia.LOGGER.error("Paths reset failed for player {}. Status: {}", playerUuid, response == null ? "no token" : response.statusCode());
                        return false;
                    }
                    String echoed = echoedScope(response.body());
                    if (!scope.equals(echoed)) {
                        Arffornia.LOGGER.error("Paths reset of player {}: the website answered scope {}, so it may have reset the whole team progression. Update the website.", playerUuid, echoed);
                        return false;
                    }
                    return true;
                })
                .exceptionally(ex -> {
                    Arffornia.LOGGER.error("Paths reset failed for player {} due to a network error: {}", playerUuid, ex.getMessage());
                    return false;
                });
    }

    @Nullable
    private String echoedScope(String responseBody) {
        try {
            JsonObject json = gson.fromJson(responseBody, JsonObject.class);
            return json != null && json.has("scope") && json.get("scope").isJsonPrimitive() ? json.get("scope").getAsString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Calls the backend to ensure a player exists in the database.
     * Creates the player if they don't. This should be called on player login.
     *
     * @param playerUuid The player's UUID.
     * @param playerName The player's current username.
     * @return A CompletableFuture that resolves to true if the player exists or was created successfully.
     */
    /** Reports the player's running playtime total for a UTC day; the website never lowers a stored total. */
    public CompletableFuture<Boolean> sendDailyPlaytime(UUID playerUuid, java.time.LocalDate day, long seconds) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compactUuid(playerUuid));
        body.addProperty("day", day.toString());
        body.addProperty("seconds", seconds);
        return postAndCheckSuccess("/players/playtime", body, "sendDailyPlaytime", playerUuid);
    }

    public CompletableFuture<Boolean> ensurePlayerExists(UUID playerUuid, String playerName) {
        JsonObject body = new JsonObject();
        body.addProperty("uuid", compactUuid(playerUuid));
        body.addProperty("username", playerName);
        return postAndCheckSuccess("/player/ensure-exists", body, "ensurePlayerExists", playerUuid);
    }

    /**
     * Sets the player's targeted milestone via the API.
     *
     * @param playerUuid  The UUID of the player making the request.
     * @param milestoneId The ID of the milestone to target.
     * @return A CompletableFuture that resolves to true on success.
     */
    public CompletableFuture<Boolean> setTargetMilestone(UUID playerUuid, @Nullable Integer milestoneId) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compactUuid(playerUuid));
        body.add("milestone_id", gson.toJsonTree(milestoneId));
        return postAndCheckSuccess("/progression/set-target", body, "setTargetMilestone", playerUuid);
    }

    /** Targets a milestone by key; the website refuses one that is done or not available (spec 017 rule 3). */
    public CompletableFuture<Boolean> setTargetMilestoneKey(UUID playerUuid, String milestoneKey) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compactUuid(playerUuid));
        body.addProperty("milestone_key", milestoneKey);
        return postAndCheckSuccess("/progression/set-target", body, "setTargetMilestoneKey", playerUuid);
    }

    /** A read-only token of the in-game progression page for this player, or null. Never logs the response body. */
    public CompletableFuture<ArfforniaApiDtos.EmbedToken> mintEmbedToken(UUID playerUuid) {
        JsonObject body = new JsonObject();
        body.addProperty("player_uuid", compactUuid(playerUuid));
        return http.sendAuthenticated(http.jsonPost("/progression/embed-tokens", gson.toJson(body)))
                .thenApply(response -> {
                    if (response == null) {
                        return null;
                    }
                    if (!ApiHttp.isSuccess(response.statusCode())) {
                        Arffornia.LOGGER.warn("API POST /progression/embed-tokens answered {} for player {}", response.statusCode(), playerUuid);
                        return null;
                    }
                    try {
                        ArfforniaApiDtos.EmbedToken token = gson.fromJson(response.body(), ArfforniaApiDtos.EmbedToken.class);
                        return token != null && token.isComplete() ? token : null;
                    } catch (RuntimeException e) {
                        Arffornia.LOGGER.warn("API POST /progression/embed-tokens returned an unreadable answer ({})", e.getClass().getSimpleName());
                        return null;
                    }
                })
                .exceptionally(ex -> {
                    Arffornia.LOGGER.warn("API POST /progression/embed-tokens failed: {}", ex.getMessage());
                    return null;
                });
    }

    /**
     * Overwrites all requirements for a given milestone with a new set from in-game.
     * This is an admin-only action.
     *
     * @param milestoneId  The ID of the milestone to update.
     * @param requirements A list of maps, where each map represents a required item.
     * @return A CompletableFuture that resolves to true on success.
     */
    public CompletableFuture<Boolean> setMilestoneRequirements(int milestoneId, List<Map<String, Object>> requirements) {
        JsonObject body = new JsonObject();
        body.add("requirements", gson.toJsonTree(requirements));
        return postAndCheckSuccess("/milestones/" + milestoneId + "/set-requirements", body, "setMilestoneRequirements", null);
    }

    /**
     * Moves a milestone item (unlock or requirement) from one milestone to another via the API.
     * This is an admin-only action.
     *
     * @param fromMilestoneId The ID of the source milestone.
     * @param toMilestoneId   The ID of the destination milestone.
     * @param itemId          The registry name of the item to move.
     * @return A CompletableFuture that resolves to true on success.
     */
    public CompletableFuture<Boolean> moveMilestoneItem(int fromMilestoneId, int toMilestoneId, String itemId) {
        JsonObject body = new JsonObject();
        body.addProperty("from_milestone_id", fromMilestoneId);
        body.addProperty("to_milestone_id", toMilestoneId);
        body.addProperty("item_id", itemId);
        return postAndCheckSuccess("/milestone-items/move", body, "moveMilestoneItem", null);
    }

}
