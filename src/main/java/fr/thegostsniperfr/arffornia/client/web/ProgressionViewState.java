package fr.thegostsniperfr.arffornia.client.web;

/** What the progression screen shows, from the page, the last session answer and how long it has been loading. */
enum ProgressionViewState {
    LOADING, READY, OFFLINE, UNAVAILABLE;

    /** Longer than the session timeout, so a lost answer is reported by the session first. */
    static final long LOAD_TIMEOUT_MS = 20_000;

    static ProgressionViewState of(boolean pageShown, boolean pageFailed, boolean sessionFailed, long loadingForMs) {
        if (pageShown && !pageFailed) {
            return sessionFailed ? OFFLINE : READY;
        }
        if (pageFailed || sessionFailed || loadingForMs > LOAD_TIMEOUT_MS) {
            return UNAVAILABLE;
        }
        return LOADING;
    }

}
