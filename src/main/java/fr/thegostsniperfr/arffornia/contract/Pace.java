package fr.thegostsniperfr.arffornia.contract;

import org.jetbrains.annotations.Nullable;

/** When to ask one endpoint again: 5 s after a failure, twice as long after each next one, 5 min at most. */
final class Pace {
    static final long FIRST_MS = 5_000;
    static final long LONGEST_MS = 5 * 60_000;

    private long delay;
    private long restUntil;
    private @Nullable String trouble;

    boolean rests(long now) {
        return now < restUntil;
    }

    boolean isTroubled() {
        return trouble != null;
    }

    void answered() {
        delay = 0;
        restUntil = 0;
        trouble = null;
    }

    /** @return whether this trouble is another one than last time, so worth a line in the logs */
    boolean failed(long now, long retryAfterMs, String reason) {
        delay = delay == 0 ? FIRST_MS : Math.min(LONGEST_MS, delay * 2);
        restUntil = now + Math.max(delay, retryAfterMs);
        return isNew(reason);
    }

    /** @return as {@link #failed} */
    boolean off(long now, String reason) {
        delay = 0;
        restUntil = now + LONGEST_MS;
        return isNew(reason);
    }

    private boolean isNew(String reason) {
        boolean isNew = !reason.equals(trouble);
        trouble = reason;
        return isNew;
    }
}
