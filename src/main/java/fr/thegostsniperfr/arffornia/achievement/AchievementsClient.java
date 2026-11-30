package fr.thegostsniperfr.arffornia.achievement;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** The website side of spec 024, as the game server sees it. Every call completes, never exceptionally. */
public interface AchievementsClient {
    /** {@code json} is null when the catalogue did not change since {@code since}; empty on a failure. */
    record CatalogueAnswer(int version, String json) {
    }

    record Unlock(UUID player, String achievementId, int level, long occurredAt, Optional<String> teamId, boolean toasted) {
    }

    /** {@code status}: {@code recorded}, {@code duplicate} or {@code refused} (with a reason). */
    record UnlockResult(UUID player, String achievementId, int level, String status, String reason) {
        static final java.util.Set<String> RETRIED = java.util.Set.of("paused", "unknown_player", "level_order");

        public boolean settled() {
            // A refusal for good (wrong source, unknown level...) is settled too: sending it again changes nothing.
            // Paused players, accounts not created yet and a level waiting for the one before are retried later.
            return !"refused".equals(status) || !RETRIED.contains(reason);
        }
    }

    record Progress(UUID player, String achievementId, long value) {
    }

    record Notice(long id, String achievementId, int level, String source, long unlockedAt, Map<String, String> name, String tier, String announce) {
    }

    record PlayerRecord(Map<String, Long> unlocks, Map<String, Long> progress, int score, boolean showBadges) {
    }

    CompletableFuture<Optional<CatalogueAnswer>> catalogue(int since);

    CompletableFuture<Optional<List<UnlockResult>>> unlocks(List<Unlock> unlocks);

    CompletableFuture<Boolean> progress(List<Progress> progress);

    CompletableFuture<Optional<List<Notice>>> notices(UUID player);

    CompletableFuture<Boolean> acknowledge(UUID player, List<Long> ids);

    CompletableFuture<Optional<PlayerRecord>> record(UUID player);

    /** In-game admin grant or revoke; the answer's count, or empty on a failure. */
    CompletableFuture<Optional<Integer>> admin(boolean grant, UUID player, String achievementId, int level, String actor, String reason);
}
