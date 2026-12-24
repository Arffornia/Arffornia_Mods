package fr.thegostsniperfr.arffornia.screen;

/**
 * What the console's Launch button says: whether the rocket can leave now, or what it waits for.
 *
 * @param secondsLeft until the wait is over, 0 when no clock runs
 */
public record LaunchState(Kind kind, int secondsLeft) {
    public enum Kind {
        NO_GOAL,
        /** Deliveries open with the first build step. */
        NOT_BUILT,
        /** Until the rocket is back and fuelled; the next goal can only be prepared. */
        AWAY,
        MISSING,
        /** Everything is there and the crane still works. */
        LOADING,
        READY
    }

    public static LaunchState of(Kind kind) {
        return new LaunchState(kind, 0);
    }

    public static LaunchState in(Kind kind, long ticks) {
        return new LaunchState(kind, (int) ((ticks + 19) / 20));
    }

    public boolean isReady() {
        return kind == Kind.READY;
    }
}
