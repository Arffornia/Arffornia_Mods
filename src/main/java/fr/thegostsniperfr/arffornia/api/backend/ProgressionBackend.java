package fr.thegostsniperfr.arffornia.api.backend;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Server-side access to progression data used by gameplay code (blocks, block entities, payload handlers).
 * <p>
 * Production uses {@link HttpProgressionBackend} (the website API). Headless tests and offline dev runs use
 * {@link InMemoryProgressionBackend}, selected with {@code -Darffornia.backend=fake}. Obtain the active instance
 * with {@link ProgressionBackends#get()}.
 * <p>
 * Futures may complete on any thread: hop back to the server thread before touching the world.
 */
public interface ProgressionBackend {

    /** Player data (active progression id) by UUID without dashes, or null on failure. */
    CompletableFuture<ArfforniaApiDtos.PlayerData> fetchPlayerData(String compactPlayerUuid);

    /** Progression (completed milestones, current target, retired), or null on failure. */
    CompletableFuture<ArfforniaApiDtos.ProgressionData> fetchProgressionData(long progressionId);

    /** Keyed state of spec 017 (milestone keys, open stage), or null on failure or while no model is published. */
    CompletableFuture<ArfforniaApiDtos.ProgressionState> fetchProgressionState(long progressionId);

    /** The published model, revalidated with {@code etag} when not null. Never completes exceptionally. */
    CompletableFuture<ArfforniaApiDtos.ModelReply> fetchProgressionModel(@Nullable String etag);

    /** Sends at most 100 events to the idempotent events endpoint. Never completes exceptionally. */
    CompletableFuture<ArfforniaApiDtos.EventsReply> sendProgressionEvents(long progressionId, List<ArfforniaApiDtos.ProgressionEvent> events);

    /** Milestone details (requirements, unlocks), or null on failure. */
    CompletableFuture<ArfforniaApiDtos.MilestoneDetails> fetchMilestoneDetails(int milestoneId);

    /** Same as {@link #fetchMilestoneDetails(int)}, with text in the given game language (e.g. {@code fr_fr}) when the backend supports it. */
    default CompletableFuture<ArfforniaApiDtos.MilestoneDetails> fetchMilestoneDetails(int milestoneId, String minecraftLanguage) {
        return fetchMilestoneDetails(milestoneId);
    }

    /** Tells the backend which party team the player was in at {@code observedAtMillis} (null = no party); false on failure. */
    CompletableFuture<Boolean> syncPlayerTeam(UUID playerUuid, @Nullable UUID teamUuid, @Nullable String teamName, @Nullable UUID teamOwner, long observedAtMillis);

    /** Sets (or clears, with null) the player's target milestone. */
    CompletableFuture<Boolean> setTargetMilestone(UUID playerUuid, @Nullable Integer milestoneId);

    /** Targets a milestone by key; false when the backend refuses it. */
    CompletableFuture<Boolean> setTargetMilestoneKey(UUID playerUuid, String milestoneKey);

    /** A read-only token of the in-game progression page, or null. */
    CompletableFuture<ArfforniaApiDtos.EmbedToken> mintEmbedToken(UUID playerUuid);

    /**
     * Admin reset (staging only); false on failure. {@code ALL}: the active progression (milestones, deliveries, target,
     * stage) and the player's paths. {@code PATHS}: only the paths (chosen path, path XP, quests, level and tour kits).
     */
    CompletableFuture<Boolean> resetProgression(UUID playerUuid, ResetScope scope);

    /** What the admin reset clears on the website; {@code wireName} is the API's {@code scope}. */
    enum ResetScope {
        ALL("all"),
        PATHS("paths");

        private final String wireName;

        ResetScope(String wireName) {
            this.wireName = wireName;
        }

        public String wireName() {
            return wireName;
        }
    }
}
