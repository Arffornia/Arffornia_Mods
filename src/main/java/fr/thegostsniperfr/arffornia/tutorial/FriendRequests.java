package fr.thegostsniperfr.arffornia.tutorial;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Who asked whom to join their team, who must wait before asking again, and the teleport an accepted player may use. */
final class FriendRequests {
    static final long REQUEST_MILLIS = 120_000, ASK_AGAIN_MILLIS = 60_000, ASK_AFTER_REFUSAL_MILLIS = 300_000, TELEPORT_MILLIS = 120_000;

    private record Pair(UUID asker, UUID friend) {
    }

    private record Teleport(UUID friend, long until) {
    }

    private final Map<Pair, Long> pendingUntil = new HashMap<>();
    /** Kept when a player logs out: a new login must not shorten the wait. */
    private final Map<Pair, Long> quietUntil = new HashMap<>();
    private final Map<UUID, Teleport> teleports = new HashMap<>();
    /** Asker to friend: a teleport to offer once neither is in a tutorial. */
    private final Map<UUID, UUID> waiting = new HashMap<>();

    /** False while {@code asker} must wait before asking {@code friend} again. */
    boolean ask(UUID asker, UUID friend, long now) {
        quietUntil.values().removeIf(until -> until <= now);
        Pair pair = new Pair(asker, friend);
        if (quietUntil.containsKey(pair)) {
            return false;
        }
        quietUntil.put(pair, now + ASK_AGAIN_MILLIS);
        pendingUntil.put(pair, now + REQUEST_MILLIS);
        return true;
    }

    /** Ends the request; false when there was none or it expired. */
    boolean answer(UUID asker, UUID friend, boolean isAccepted, long now) {
        Pair pair = new Pair(asker, friend);
        Long until = pendingUntil.remove(pair);
        if (until == null || until <= now) {
            return false;
        }
        if (!isAccepted) {
            quietUntil.put(pair, now + ASK_AFTER_REFUSAL_MILLIS);
        }
        return true;
    }

    void offerTeleport(UUID asker, UUID friend, long now) {
        waiting.remove(asker);
        teleports.put(asker, new Teleport(friend, now + TELEPORT_MILLIS));
    }

    void offerTeleportLater(UUID asker, UUID friend) {
        teleports.remove(asker);
        waiting.put(asker, friend);
    }

    /** Asker to friend, for each teleport that waits for {@code player}. */
    Map<UUID, UUID> waitingFor(UUID player) {
        Map<UUID, UUID> found = new HashMap<>(waiting);
        found.entrySet().removeIf(pair -> !pair.getKey().equals(player) && !pair.getValue().equals(player));
        return found;
    }

    void forgetWaiting(UUID asker) {
        waiting.remove(asker);
    }

    /** Uses the one teleport of {@code asker} to {@code friend}; false when there is none or it expired. */
    boolean useTeleport(UUID asker, UUID friend, long now) {
        Teleport offered = teleports.get(asker);
        if (offered == null || !offered.friend().equals(friend)) {
            return false;
        }
        teleports.remove(asker);
        return offered.until() > now;
    }

    void forget(UUID player) {
        pendingUntil.keySet().removeIf(pair -> pair.asker().equals(player) || pair.friend().equals(player));
        teleports.remove(player);
        waiting.entrySet().removeIf(pair -> pair.getKey().equals(player) || pair.getValue().equals(player));
    }
}
