package fr.thegostsniperfr.arffornia.paths;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** The website's path endpoints (spec 027). Futures never complete exceptionally: a failure is a null, an empty or its own constant. */
public interface PathsClient {
    record KitItem(String item, int count) {
    }

    /** The first kit of a path, and the name of each of its levels by language. */
    record Offer(List<KitItem> kit, List<Map<String, String>> levelNames) {
        static final Offer NONE = new Offer(List.of(), List.of());
    }

    /** What the player meets: where they stand, and what each path offers by key. */
    record Meeting(PathState state, Map<String, Offer> offers) {
    }

    enum Choice { CHOSEN, TOO_SOON, FAILED }

    /** What became of a report. {@code SETTLED} also covers one the website already had. */
    enum Verdict { SETTLED, NOT_ACTIVE, UNKNOWN_QUEST, REFUSED, RETRY }

    /** {@code state} comes with {@code SETTLED} only. */
    record Answer(Verdict verdict, @Nullable PathState state) {
        static Answer of(Verdict verdict) {
            return new Answer(verdict, null);
        }
    }

    /** {@code json} is null when the catalogue is still the one of {@code since}. */
    record QuestsAnswer(@Nullable String json) {
    }

    CompletableFuture<Meeting> meet(UUID player);

    CompletableFuture<Choice> choose(UUID player, String path);

    CompletableFuture<Optional<QuestsAnswer>> quests(@Nullable String since);

    /** A quest of the active path is done. */
    CompletableFuture<Answer> questDone(UUID player, String path, String quest, String idempotencyKey);

    /** The tour is done. Its items are already the player's: the mod gave them on the way out. */
    CompletableFuture<Answer> tourDone(UUID player);
}
