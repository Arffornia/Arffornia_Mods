package fr.thegostsniperfr.arffornia.client.web;

/** Whether the current browser's page failed to load. Client thread; reset when the browser is replaced. */
final class PageLoad {
    /** Chromium's net::ERR_ABORTED: a navigation replaced by another. */
    private static final int ERR_ABORTED = -3;

    private boolean failed;

    boolean failed() {
        return failed;
    }

    /** A 5xx is a proxy answering for a website that is down. CEF also ends a failed load here, so this never clears a failure. */
    void onLoadEnd(int httpStatus) {
        failed |= httpStatus >= 500;
    }

    void onLoadFailed(int chromiumErrorCode) {
        failed |= chromiumErrorCode != ERR_ABORTED;
    }

    void reset() {
        failed = false;
    }
}
