package fr.thegostsniperfr.arffornia.paths;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** The website's path endpoints (spec 027). Futures never complete exceptionally: a failure is a null or {@link Choice#FAILED}. */
public interface PathsClient {
    record KitItem(String item, int count) {
    }

    /** What the player meets: their active path, null before the first pick, and the first kit of each path by key. */
    record Meeting(@Nullable String active, Map<String, List<KitItem>> firstKits) {
    }

    enum Choice { CHOSEN, TOO_SOON, FAILED }

    CompletableFuture<Meeting> meet(UUID player);

    CompletableFuture<Choice> choose(UUID player, String path);
}
