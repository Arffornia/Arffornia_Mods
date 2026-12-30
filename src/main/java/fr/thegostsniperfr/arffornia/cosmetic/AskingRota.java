package fr.thegostsniperfr.arffornia.cosmetic;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Whom to ask the website about next: who has waited longest first, and less and less often who gets no answer. Times are server ticks. */
final class AskingRota {
    private static final int LONGEST_WAIT = 10;

    private final Map<UUID, Integer> due = new HashMap<>();
    private final Map<UUID, Integer> unanswered = new HashMap<>();

    /** A player not seen before is due now. */
    List<UUID> next(Collection<UUID> online, int now, int atMost) {
        return online.stream().filter(id -> due.computeIfAbsent(id, added -> now) <= now)
                .sorted(Comparator.comparing(due::get)).limit(atMost).toList();
    }

    void asked(UUID id, int now, int interval) {
        due.put(id, now + interval);
    }

    void unanswered(UUID id, int now, int interval) {
        due.put(id, now + interval * Math.min(LONGEST_WAIT, unanswered.merge(id, 1, Integer::sum)));
    }

    void answered(UUID id) {
        unanswered.remove(id);
    }

    void forget(UUID id) {
        due.remove(id);
        unanswered.remove(id);
    }

    void clear() {
        due.clear();
        unanswered.clear();
    }
}
