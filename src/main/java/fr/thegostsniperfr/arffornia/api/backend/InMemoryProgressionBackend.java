package fr.thegostsniperfr.arffornia.api.backend;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * In-memory backend for GameTests and offline dev runs ({@code -Darffornia.backend=fake}).
 * Reads complete immediately; {@link #sendProgressionEvents} completes after a short delay, like a network call.
 * State is shared, so tests should use distinct ids.
 */
public final class InMemoryProgressionBackend implements ProgressionBackend {
    /** Delay applied to write calls to mimic network latency. */
    private static final long ASYNC_DELAY_MS = 50;

    private final Map<String, Long> activeProgressionByPlayer = new ConcurrentHashMap<>();
    private final Map<Long, Set<Integer>> completedByProgression = new ConcurrentHashMap<>();
    private final Map<Integer, ArfforniaApiDtos.MilestoneDetails> milestones = new ConcurrentHashMap<>();
    private final Map<String, Integer> targetByPlayer = new ConcurrentHashMap<>();
    private final Map<String, String> targetKeyByPlayer = new ConcurrentHashMap<>();
    private final Map<String, Integer> embedTokensByPlayer = new ConcurrentHashMap<>();
    private final Set<Long> retiredProgressions = ConcurrentHashMap.newKeySet();
    private final Map<Long, Set<String>> completedKeysByProgression = new ConcurrentHashMap<>();
    private final Map<Long, Integer> openStageByProgression = new ConcurrentHashMap<>();
    private final Map<Long, Set<String>> seenEventIds = new ConcurrentHashMap<>();
    private final Set<Long> unreachableProgressions = ConcurrentHashMap.newKeySet();
    private final Set<String> unreachablePlayers = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> progressionAfterTeamSync = new ConcurrentHashMap<>();
    private final Map<String, List<TeamSync>> teamSyncs = new ConcurrentHashMap<>();
    private final Map<Long, Long> keptByMerged = new ConcurrentHashMap<>();
    private final Map<String, Integer> playerCalls = new ConcurrentHashMap<>();
    private final Map<Long, List<ArfforniaApiDtos.ProgressionEvent>> receivedEvents = new ConcurrentHashMap<>();
    private final Map<String, ArfforniaApiDtos.ModelMilestone> modelMilestones = new ConcurrentHashMap<>();
    private final Set<String> refusedMilestones = ConcurrentHashMap.newKeySet();
    private final Map<Long, Runnable> whenEventsLeave = new ConcurrentHashMap<>();
    /** The open stage of these progressions, whose module opens the next stage once it is delivered. */
    private final Map<Long, ArfforniaApiDtos.StageState> stages = new ConcurrentHashMap<>();
    private final Map<String, List<ResetScope>> resetScopesByPlayer = new ConcurrentHashMap<>();

    public static String compact(UUID uuid) {
        return uuid.toString().replace("-", "");
    }

    // ---- test setup -------------------------------------------------------------------------------------------

    /** Runs {@code look} on the server thread each time the game sends events of {@code progressionId}. */
    public void whenEventsLeave(long progressionId, Runnable look) {
        whenEventsLeave.put(progressionId, look);
    }

    /** Links a player to a progression (their "active progression"). */
    public InMemoryProgressionBackend linkPlayer(UUID player, long progressionId) {
        activeProgressionByPlayer.put(compact(player), progressionId);
        completedByProgression.computeIfAbsent(progressionId, id -> ConcurrentHashMap.newKeySet());
        return this;
    }

    /** The website no longer answers for this progression, as when its read fails. */
    public InMemoryProgressionBackend forgetProgression(long progressionId) {
        completedByProgression.remove(progressionId);
        return this;
    }

    public InMemoryProgressionBackend createProgression(long progressionId) {
        completedByProgression.computeIfAbsent(progressionId, id -> ConcurrentHashMap.newKeySet());
        return this;
    }

    public InMemoryProgressionBackend completeMilestone(long progressionId, int milestoneId) {
        completedByProgression.computeIfAbsent(progressionId, id -> ConcurrentHashMap.newKeySet()).add(milestoneId);
        return this;
    }

    /** The website stops describing this milestone, as when it goes down. */
    public InMemoryProgressionBackend forgetMilestone(String key) {
        milestones.values().removeIf(details -> key.equals(details.key()));
        return this;
    }

    public InMemoryProgressionBackend putMilestone(ArfforniaApiDtos.MilestoneDetails details) {
        milestones.put(details.id(), details);
        return this;
    }

    /** Marks a progression as retired, as when its team is soft-deleted on the website. */
    public InMemoryProgressionBackend retire(long progressionId) {
        retiredProgressions.add(progressionId);
        return this;
    }

    public InMemoryProgressionBackend setOpenStage(long progressionId, int stage) {
        openStageByProgression.put(progressionId, stage);
        return this;
    }

    /** Describes the open stage as the website does; it is passed once its threshold and module are reached. */
    public InMemoryProgressionBackend setStage(long progressionId, int stage, int done, int total, double threshold, String item, int count) {
        openStageByProgression.put(progressionId, stage);
        stages.put(progressionId, new ArfforniaApiDtos.StageState(stage, true, done, total, threshold, List.of(new ArfforniaApiDtos.ModuleItem(item, count, 0))));
        return this;
    }

    /** How many of the open stage's module items this progression delivered. */
    public int moduleDelivered(long progressionId) {
        return stages.get(progressionId).module().getFirst().delivered();
    }

    private ArfforniaApiDtos.EventResult deliverModule(long progressionId, ArfforniaApiDtos.ProgressionEvent event, Set<String> seen) {
        if (seen.contains(event.id())) {
            return new ArfforniaApiDtos.EventResult(event.id(), ArfforniaApiDtos.EventResult.DUPLICATE, null);
        }
        ArfforniaApiDtos.StageState stage = stages.get(progressionId);
        ArfforniaApiDtos.ModuleItem part = stage == null ? null : stage.module().getFirst();
        if (part == null || !part.item().equals(event.item()) || openStageByProgression.get(progressionId) != event.stage()) {
            return new ArfforniaApiDtos.EventResult(event.id(), ArfforniaApiDtos.EventResult.REJECTED, "stage_not_current");
        }
        seen.add(event.id());
        int delivered = part.delivered() + event.count();
        stages.put(progressionId, new ArfforniaApiDtos.StageState(stage.number(), true, stage.done(), stage.total(), stage.threshold(),
                List.of(new ArfforniaApiDtos.ModuleItem(part.item(), part.count(), delivered))));
        if (delivered >= part.count() && stage.done() >= stage.threshold() * stage.total()) {
            openStageByProgression.put(progressionId, stage.number() + 1);
        }
        return new ArfforniaApiDtos.EventResult(event.id(), ArfforniaApiDtos.EventResult.APPLIED, null);
    }

    /** Adds a milestone to the published model (shared by every test, so use distinct keys). */
    public InMemoryProgressionBackend putModelMilestone(String key, int stage, String... requires) {
        return putModelMilestone(key, Map.of("en", key), stage, requires);
    }

    public InMemoryProgressionBackend putModelMilestone(String key, Map<String, String> title, int stage, String[] requires) {
        return putModelMilestone(new ArfforniaApiDtos.ModelMilestone(key, stage, List.of(requires), title, null, null));
    }

    public InMemoryProgressionBackend putModelMilestone(ArfforniaApiDtos.ModelMilestone milestone) {
        modelMilestones.put(milestone.key(), milestone);
        return this;
    }

    /** Makes the events endpoint reject this milestone as not available, as the website does when its rule 3 disagrees with the game. */
    public InMemoryProgressionBackend refuseMilestone(String key) {
        refusedMilestones.add(key);
        return this;
    }

    public InMemoryProgressionBackend allowMilestone(String key) {
        refusedMilestones.remove(key);
        return this;
    }

    public ArfforniaApiDtos.ModelDocument model() {
        return new ArfforniaApiDtos.ModelDocument(1, List.copyOf(modelMilestones.values()));
    }

    /** While set, events for this progression get no answer, as when the website is down (per id, so parallel tests do not interfere). */
    public InMemoryProgressionBackend setUnreachable(long progressionId, boolean unreachable) {
        if (unreachable) {
            unreachableProgressions.add(progressionId);
        } else {
            unreachableProgressions.remove(progressionId);
        }
        return this;
    }

    /** While set, reads of this player's data get no answer, as when the website is down. */
    public InMemoryProgressionBackend setUnreachable(UUID player, boolean unreachable) {
        if (unreachable) {
            unreachablePlayers.add(compact(player));
        } else {
            unreachablePlayers.remove(compact(player));
        }
        return this;
    }

    /** The next team sync of this player links them to {@code progressionId}, as the website does when they change team. */
    public InMemoryProgressionBackend onTeamSync(UUID player, long progressionId) {
        progressionAfterTeamSync.put(compact(player), progressionId);
        return this;
    }

    /** One accepted team sync: no team for a departure. */
    public record TeamSync(@Nullable UUID team, long observedAt) {
    }

    public List<TeamSync> teamSyncs(UUID player) {
        return List.copyOf(teamSyncs.getOrDefault(compact(player), List.of()));
    }

    /** From now on {@code kept} answers for {@code unused}, as when a founder takes their team's progression back. */
    public InMemoryProgressionBackend mergeProgressions(long unused, long kept) {
        keptByMerged.put(unused, kept);
        return this;
    }

    /** Player data reads and team syncs received for this player, answered or not. */
    public int playerCalls(UUID player) {
        return playerCalls.getOrDefault(compact(player), 0);
    }

    public boolean isCompleted(long progressionId, String milestoneKey) {
        return completedKeysByProgression.getOrDefault(progressionId, Set.of()).contains(milestoneKey);
    }

    /** Every event the website accepted an answer for, duplicates included. */
    public List<ArfforniaApiDtos.ProgressionEvent> receivedEvents(long progressionId) {
        return List.copyOf(receivedEvents.getOrDefault(progressionId, List.of()));
    }

    public boolean isCompleted(long progressionId, int milestoneId) {
        return completedByProgression.getOrDefault(progressionId, Set.of()).contains(milestoneId);
    }

    // ---- ProgressionBackend -----------------------------------------------------------------------------------

    @Override
    public CompletableFuture<ArfforniaApiDtos.PlayerData> fetchPlayerData(String compactPlayerUuid) {
        playerCalls.merge(compactPlayerUuid, 1, Integer::sum);
        if (unreachablePlayers.contains(compactPlayerUuid)) {
            return CompletableFuture.completedFuture(null);
        }
        Long progressionId = activeProgressionByPlayer.get(compactPlayerUuid);
        return CompletableFuture.completedFuture(progressionId == null ? null : new ArfforniaApiDtos.PlayerData(progressionId));
    }

    @Override
    public CompletableFuture<Boolean> syncPlayerTeam(UUID playerUuid, @Nullable UUID teamUuid, @Nullable String teamName, @Nullable UUID teamOwner, long observedAtMillis) {
        String player = compact(playerUuid);
        playerCalls.merge(player, 1, Integer::sum);
        if (unreachablePlayers.contains(player)) {
            return CompletableFuture.completedFuture(false);
        }
        teamSyncs.computeIfAbsent(player, id -> new CopyOnWriteArrayList<>()).add(new TeamSync(teamUuid, observedAtMillis));
        Long progressionId = progressionAfterTeamSync.remove(player);
        if (progressionId != null) {
            linkPlayer(playerUuid, progressionId);
        }
        return CompletableFuture.completedFuture(true);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.ProgressionData> fetchProgressionData(long progressionId) {
        Set<Integer> completed = completedByProgression.get(progressionId);
        if (completed == null) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.completedFuture(
                new ArfforniaApiDtos.ProgressionData((int) progressionId, new ArrayList<>(completed), targetOf(progressionId),
                        retiredProgressions.contains(progressionId)));
    }

    /** The website answers the target of the progression's players as {@code current_milestone_id}. */
    @Nullable
    private Integer targetOf(long progressionId) {
        return activeProgressionByPlayer.entrySet().stream()
                .filter(e -> e.getValue() == progressionId)
                .map(e -> targetByPlayer.get(e.getKey()))
                .filter(java.util.Objects::nonNull)
                .findFirst().orElse(null);
    }

    @Nullable
    private String targetKeyOf(long progressionId) {
        return activeProgressionByPlayer.entrySet().stream()
                .filter(e -> e.getValue() == progressionId)
                .map(e -> targetKeyByPlayer.get(e.getKey()))
                .filter(java.util.Objects::nonNull)
                .findFirst().orElse(null);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.ProgressionState> fetchProgressionState(long progressionId) {
        if (!completedByProgression.containsKey(progressionId)) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.completedFuture(state(keptByMerged.getOrDefault(progressionId, progressionId)));
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.ModelReply> fetchProgressionModel(@Nullable String etag) {
        return CompletableFuture.completedFuture(new ArfforniaApiDtos.ModelReply(200, "test-" + modelMilestones.size(), model()));
    }

    /** Same answers as the website: duplicate by event id or by milestone key, 409 for a retired progression. */
    @Override
    public CompletableFuture<ArfforniaApiDtos.EventsReply> sendProgressionEvents(long progressionId, List<ArfforniaApiDtos.ProgressionEvent> events) {
        whenEventsLeave.getOrDefault(progressionId, () -> { }).run();
        return CompletableFuture.supplyAsync(() -> {
            if (unreachableProgressions.contains(progressionId)) {
                return ArfforniaApiDtos.EventsReply.noAnswer();
            }
            if (!completedByProgression.containsKey(progressionId)) {
                return new ArfforniaApiDtos.EventsReply(404, null);
            }
            if (retiredProgressions.contains(progressionId)) {
                return new ArfforniaApiDtos.EventsReply(409, null);
            }
            Set<String> seen = seenEventIds.computeIfAbsent(progressionId, id -> ConcurrentHashMap.newKeySet());
            Set<String> done = completedKeysByProgression.computeIfAbsent(progressionId, id -> ConcurrentHashMap.newKeySet());
            List<ArfforniaApiDtos.EventResult> results = new ArrayList<>();
            for (ArfforniaApiDtos.ProgressionEvent event : events) {
                receivedEvents.computeIfAbsent(progressionId, id -> new CopyOnWriteArrayList<>()).add(event);
                if (ArfforniaApiDtos.ProgressionEvent.MODULE_DELIVERED.equals(event.type())) {
                    results.add(deliverModule(progressionId, event, seen));
                    continue;
                }
                if (refusedMilestones.contains(event.milestone())) {
                    results.add(new ArfforniaApiDtos.EventResult(event.id(), ArfforniaApiDtos.EventResult.REJECTED, "milestone_unavailable"));
                    continue;
                }
                boolean applied = seen.add(event.id()) && done.add(event.milestone());
                results.add(new ArfforniaApiDtos.EventResult(event.id(),
                        applied ? ArfforniaApiDtos.EventResult.APPLIED : ArfforniaApiDtos.EventResult.DUPLICATE, null));
            }
            return new ArfforniaApiDtos.EventsReply(200, new ArfforniaApiDtos.EventsResponse(results, state(progressionId)));
        }, CompletableFuture.delayedExecutor(ASYNC_DELAY_MS, TimeUnit.MILLISECONDS));
    }

    private ArfforniaApiDtos.ProgressionState state(long progressionId) {
        List<ArfforniaApiDtos.CompletedMilestone> completed = completedKeysByProgression.getOrDefault(progressionId, Set.of()).stream()
                .sorted().map(key -> new ArfforniaApiDtos.CompletedMilestone(key, "2026-01-01T00:00:00Z")).toList();
        return new ArfforniaApiDtos.ProgressionState(progressionId, 1, retiredProgressions.contains(progressionId),
                openStageByProgression.getOrDefault(progressionId, 1), targetKeyOf(progressionId), completed,
                Optional.ofNullable(stages.get(progressionId)).map(List::of).orElse(null));
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.MilestoneDetails> fetchMilestoneDetails(int milestoneId) {
        return CompletableFuture.completedFuture(milestones.get(milestoneId));
    }

    @Override
    public CompletableFuture<Boolean> setTargetMilestone(UUID playerUuid, @Nullable Integer milestoneId) {
        targetKeyByPlayer.remove(compact(playerUuid));
        if (milestoneId == null) {
            targetByPlayer.remove(compact(playerUuid));
        } else {
            targetByPlayer.put(compact(playerUuid), milestoneId);
        }
        return CompletableFuture.completedFuture(true);
    }

    @Override
    public CompletableFuture<Boolean> setTargetMilestoneKey(UUID playerUuid, String milestoneKey) {
        targetKeyByPlayer.put(compact(playerUuid), milestoneKey);
        targetByPlayer.remove(compact(playerUuid));
        milestones.values().stream().filter(details -> milestoneKey.equals(details.key())).findFirst()
                .ifPresent(details -> targetByPlayer.put(compact(playerUuid), details.id()));
        return CompletableFuture.completedFuture(true);
    }

    /** The key last targeted through {@link #setTargetMilestoneKey}, or null after a clear or when none was. */
    @Nullable
    public String targetKeyOf(UUID playerUuid) {
        return targetKeyByPlayer.get(compact(playerUuid));
    }

    /** Offline dev runs point the page at a local website ({@code php artisan serve}). */
    @Override
    public CompletableFuture<ArfforniaApiDtos.EmbedToken> mintEmbedToken(UUID playerUuid) {
        int minted = embedTokensByPlayer.merge(compact(playerUuid), 1, Integer::sum);
        String url = System.getProperty("arffornia.embedUrl", "http://127.0.0.1:8000/embed/progression");
        return CompletableFuture.completedFuture(new ArfforniaApiDtos.EmbedToken("fake-embed-token-" + minted, System.currentTimeMillis() / 1000 + 900, url));
    }

    @Override
    public CompletableFuture<Boolean> resetProgression(UUID playerUuid, ResetScope scope) {
        String player = compact(playerUuid);
        if (unreachablePlayers.contains(player)) {
            return CompletableFuture.completedFuture(false);
        }
        if (scope == ResetScope.PATHS) {
            resetScopesByPlayer.computeIfAbsent(player, p -> new CopyOnWriteArrayList<>()).add(scope);
            return CompletableFuture.completedFuture(true);
        }
        Long progressionId = activeProgressionByPlayer.get(player);
        if (progressionId == null || !completedByProgression.containsKey(progressionId)) {
            return CompletableFuture.completedFuture(false);
        }
        resetScopesByPlayer.computeIfAbsent(player, p -> new CopyOnWriteArrayList<>()).add(scope);
        completedByProgression.get(progressionId).clear();
        completedKeysByProgression.remove(progressionId);
        openStageByProgression.remove(progressionId);
        seenEventIds.remove(progressionId);
        activeProgressionByPlayer.entrySet().stream().filter(e -> e.getValue().equals(progressionId)).map(Map.Entry::getKey)
                .forEach(member -> {
                    targetByPlayer.remove(member);
                    targetKeyByPlayer.remove(member);
                });
        return CompletableFuture.completedFuture(true);
    }

    /** The scopes of the resets the website accepted for this player, oldest first. */
    public List<ResetScope> resetScopesOf(UUID playerUuid) {
        return List.copyOf(resetScopesByPlayer.getOrDefault(compact(playerUuid), List.of()));
    }

    /** Completes a milestone by key, as an acknowledged Space Elevator delivery would. */
    public InMemoryProgressionBackend completeMilestoneKey(long progressionId, String milestoneKey) {
        completedKeysByProgression.computeIfAbsent(progressionId, id -> ConcurrentHashMap.newKeySet()).add(milestoneKey);
        return this;
    }

    public int embedTokensMinted(UUID playerUuid) {
        return embedTokensByPlayer.getOrDefault(compact(playerUuid), 0);
    }
}
