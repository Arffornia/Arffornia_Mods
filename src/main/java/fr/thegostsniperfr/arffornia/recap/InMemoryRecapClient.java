package fr.thegostsniperfr.arffornia.recap;

import com.google.gson.JsonParser;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stands for the website in GameTests and dev runs, where it has nothing to tell unless a test says so. */
public final class InMemoryRecapClient implements RecapClient {
    public record Asked(long since, String language) {
    }

    private final Map<UUID, CompletableFuture<Recap>> answers = new ConcurrentHashMap<>();
    private final Map<UUID, List<Asked>> asked = new ConcurrentHashMap<>();

    /** The website answers this body from now on. */
    public void answer(UUID player, String body) {
        answers.put(player, CompletableFuture.completedFuture(Recap.parse(JsonParser.parseString(body))));
    }

    /** The website answers when, and what, the test completes. */
    public CompletableFuture<Recap> answerLater(UUID player) {
        return answers.compute(player, (id, before) -> new CompletableFuture<>());
    }

    public List<Asked> askedFor(UUID player) {
        return asked.getOrDefault(player, List.of());
    }

    @Override
    public CompletableFuture<Recap> recap(UUID player, long since, String language) {
        asked.computeIfAbsent(player, id -> new CopyOnWriteArrayList<>()).add(new Asked(since, language));
        return answers.getOrDefault(player, CompletableFuture.completedFuture(Recap.NOTHING));
    }
}
