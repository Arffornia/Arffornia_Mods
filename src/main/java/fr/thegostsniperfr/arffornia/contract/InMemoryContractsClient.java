package fr.thegostsniperfr.arffornia.contract;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Stands for the website in GameTests and dev runs, where no contract runs until {@link #open}. */
public final class InMemoryContractsClient implements ContractsClient {
    /** What the website does in place of its normal answer. */
    public enum Trouble { NONE, DOWN, ANSWER_LOST, SHARES_DOWN, OFF }

    private Trouble trouble = Trouble.NONE;
    private JsonObject contract;
    private int shareMax;
    private long previous;
    private boolean playersUnknown;
    private final Map<UUID, Integer> shares = new HashMap<>();
    private final Map<UUID, JsonObject> answers = new HashMap<>();
    private final List<Delivery> received = new ArrayList<>();

    /** A fresh contract whose half is {@code goal / 2}, with nothing done. */
    public void open(long id, int goal, int target, String criteria) {
        previous = contract == null ? 0 : contract.get("id").getAsLong();
        contract = JsonParser.parseString("""
                {"id": %d, "key": "test", "status": "open", "criteria": %s, "target": %d, "icon": "minecraft:bread",
                 "task": {"en": "Craft bread", "fr": "Fabriquer du pain"}, "goal": %d, "delivered": 0, "lifted": 0, "share_max": %d, "goal_covered": false}"""
                .formatted(id, criteria, target, goal, goal / 2)).getAsJsonObject();
        shareMax = goal / 2;
        shares.clear();
    }

    public void reset() {
        trouble = Trouble.NONE;
        contract = null;
        previous = 0;
        playersUnknown = false;
        shares.clear();
        answers.clear();
        received.clear();
    }

    public void behave(Trouble next) {
        trouble = next;
    }

    /** Until {@link #ensurePlayer} is called. */
    public void forgetPlayers() {
        playersUnknown = true;
    }

    /** Shares done by the others. */
    public void addShares(int count) {
        shares.merge(new UUID(0, 0), count, Integer::sum);
    }

    /** An evening locks in what is done; {@code completed} when that is the whole goal. */
    public void evening(boolean completed) {
        contract.addProperty("lifted", total());
        contract.addProperty("status", completed ? "completed" : "open");
        if (completed) {
            contract.add("share_max", JsonNull.INSTANCE);
        }
    }

    public List<Delivery> received(UUID player) {
        return received.stream().filter(delivery -> delivery.player().equals(player)).toList();
    }

    /** For every player, the unknown ones too. */
    public int receivedInAll() {
        return received.size();
    }

    public int sharesOf(UUID player) {
        return shares.getOrDefault(player, 0);
    }

    private int total() {
        return shares.values().stream().mapToInt(Integer::intValue).sum();
    }

    private Answer answer(JsonObject body) {
        if (contract == null) {
            body.add("contract", JsonNull.INSTANCE);
        } else {
            contract.addProperty("delivered", total());
            contract.addProperty("goal_covered", total() >= contract.get("goal").getAsInt());
            body.add("contract", contract.deepCopy());
        }
        return trouble == Trouble.ANSWER_LOST ? Answer.failed("no answer") : Answer.ok(body);
    }

    private Answer unavailable() {
        return trouble == Trouble.OFF ? new Answer(Status.OFF, new JsonObject(), 0, "status 404") : Answer.failed("down");
    }

    private boolean isAway() {
        return trouble == Trouble.OFF || trouble == Trouble.DOWN;
    }

    @Override
    public CompletableFuture<Answer> current() {
        return CompletableFuture.completedFuture(isAway() ? unavailable() : answer(new JsonObject()));
    }

    @Override
    public CompletableFuture<Answer> deliver(Delivery delivery) {
        received.add(delivery);
        if (isAway() || trouble == Trouble.SHARES_DOWN) {
            return CompletableFuture.completedFuture(unavailable());
        }
        JsonObject result = answers.computeIfAbsent(delivery.id(), id -> decide(delivery));
        JsonArray results = new JsonArray();
        results.add(result);
        JsonObject body = new JsonObject();
        body.add("results", results);
        return CompletableFuture.completedFuture(answer(body));
    }

    private JsonObject decide(Delivery delivery) {
        int before = sharesOf(delivery.player());
        if (previous != 0 && delivery.contract() == previous) {
            // The website still takes a first share that was done in time.
            return result(delivery, null, 1);
        }
        String reason = playersUnknown ? "unknown_player" : contract == null || contract.get("id").getAsLong() != delivery.contract() ? "contract_closed"
                : before > 0 && total() >= contract.get("goal").getAsInt() ? "goal_covered" : before >= shareMax ? "share_limit" : null;
        if (reason == null) {
            shares.merge(delivery.player(), 1, Integer::sum);
        }
        return result(delivery, reason, sharesOf(delivery.player()));
    }

    private static JsonObject result(Delivery delivery, String reason, int shares) {
        JsonObject result = new JsonObject();
        result.addProperty("id", delivery.id().toString());
        result.addProperty("accepted", reason == null ? 1 : 0);
        result.addProperty("reason", reason);
        result.addProperty("player_crates", shares);
        return result;
    }

    @Override
    public CompletableFuture<Boolean> ensurePlayer(UUID player, String name) {
        playersUnknown = false;
        return CompletableFuture.completedFuture(true);
    }
}
