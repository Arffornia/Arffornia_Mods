package fr.thegostsniperfr.arffornia.network;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lets each player make {@code burst} requests in a row, then one every {@code intervalMillis}. Not cleared at logout: a
 * new login must not refill it.
 */
final class RequestBudget {
    private final int burst;
    private final long intervalMillis;
    /** When the player's budget is full again. */
    private final Map<UUID, Long> fullAt = new HashMap<>();

    RequestBudget(int burst, long intervalMillis) {
        this.burst = burst;
        this.intervalMillis = intervalMillis;
    }

    boolean take(UUID player, long now) {
        fullAt.values().removeIf(at -> at <= now);
        long next = Math.max(now, fullAt.getOrDefault(player, now)) + intervalMillis;
        if (next - now > burst * intervalMillis) {
            return false;
        }
        fullAt.put(player, next);
        return true;
    }
}
