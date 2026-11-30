package fr.thegostsniperfr.arffornia.achievement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** The website as GameTests and offline runs see it: records what it is sent, answers every unlock as recorded. */
public final class InMemoryAchievementsClient implements AchievementsClient {
    private final List<Unlock> received = Collections.synchronizedList(new ArrayList<>());

    public List<Unlock> received() {
        return List.copyOf(received);
    }

    public void clear() {
        received.clear();
    }

    @Override
    public CompletableFuture<Optional<CatalogueAnswer>> catalogue(int since) {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<Optional<List<UnlockResult>>> unlocks(List<Unlock> unlocks) {
        received.addAll(unlocks);
        return CompletableFuture.completedFuture(Optional.of(unlocks.stream()
                .map(u -> new UnlockResult(u.player(), u.achievementId(), u.level(), "recorded", "")).toList()));
    }

    @Override
    public CompletableFuture<Boolean> progress(List<Progress> progress) {
        return CompletableFuture.completedFuture(true);
    }

    @Override
    public CompletableFuture<Optional<List<Notice>>> notices(UUID player) {
        return CompletableFuture.completedFuture(Optional.of(List.of()));
    }

    @Override
    public CompletableFuture<Boolean> acknowledge(UUID player, List<Long> ids) {
        return CompletableFuture.completedFuture(true);
    }

    @Override
    public CompletableFuture<Optional<PlayerRecord>> record(UUID player) {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<Optional<Integer>> admin(boolean grant, UUID player, String achievementId, int level, String actor, String reason) {
        return CompletableFuture.completedFuture(Optional.empty());
    }
}
