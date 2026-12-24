package fr.thegostsniperfr.arffornia.contract;

/** When to ask the website again: 5 s after a failure, twice as long after each next one, 5 min at most. */
final class Pace {
    static final long FIRST_MS = 5_000;
    static final long LONGEST_MS = 5 * 60_000;

    private long delay;
    private long restUntil;

    boolean rests(long now) {
        return now < restUntil;
    }

    void answered() {
        delay = 0;
        restUntil = 0;
    }

    void failed(long now, long retryAfterMs) {
        delay = delay == 0 ? FIRST_MS : Math.min(LONGEST_MS, delay * 2);
        restUntil = now + Math.max(delay, retryAfterMs);
    }

    void off(long now) {
        delay = 0;
        restUntil = now + LONGEST_MS;
    }
}
