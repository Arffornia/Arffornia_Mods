package fr.thegostsniperfr.arffornia.client.screen.smelter;

/**
 * The time left on the batch in the machine, measured from how fast the synced progress rose since the batch started or
 * the screen opened. The client never knows the recipe or how fast the fire drives it, so the rate it sees is the
 * honest one; it says nothing until it has watched for {@value #MIN_WATCH_MS} ms.
 */
public final class BatchClock {
    static final long MIN_WATCH_MS = 1000;
    private static final int MIN_RISE = 5;

    private long since = -1;
    private int from;
    private int last;
    private int secondsLeft = -1;

    /** Feeds the progress (thousandths) at {@code nowMs}; a stop or a progress that drops starts the watch again. */
    public void sample(long nowMs, int progress, boolean running) {
        if (!running || since < 0 || progress < last) {
            since = running ? nowMs : -1;
            from = progress;
            last = progress;
            secondsLeft = -1;
            return;
        }
        last = progress;
        long watched = nowMs - since;
        int rise = progress - from;
        if (watched < MIN_WATCH_MS || rise < MIN_RISE) {
            return;
        }
        double perMs = rise / (double) watched;
        secondsLeft = (int) Math.ceil((1000 - progress) / perMs / 1000);
    }

    /** Whole seconds to the end of the batch, or -1 while unknown. */
    public int secondsLeft() {
        return secondsLeft;
    }
}
