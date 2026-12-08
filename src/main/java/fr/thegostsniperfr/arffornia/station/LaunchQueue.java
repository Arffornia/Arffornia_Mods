package fr.thegostsniperfr.arffornia.station;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;

/** Launches waiting their turn: at most {@code capacity} wait, and one leaves every {@code intervalTicks} at most. */
public final class LaunchQueue<T> {
    private final int capacity;
    private final long intervalTicks;
    private final ArrayDeque<T> waiting = new ArrayDeque<>();
    private long lastLaunch;
    private boolean launched;

    public LaunchQueue(int capacity, long intervalTicks) {
        this.capacity = capacity;
        this.intervalTicks = intervalTicks;
    }

    /** False when the queue is full: the launch is dropped. */
    public boolean offer(T launch) {
        if (waiting.size() >= capacity) {
            return false;
        }
        waiting.add(launch);
        return true;
    }

    public Optional<T> poll(long tick) {
        if (waiting.isEmpty() || launched && tick - lastLaunch < intervalTicks && tick >= lastLaunch) {
            return Optional.empty();
        }
        launched = true;
        lastLaunch = tick;
        return Optional.of(waiting.poll());
    }

    public int size() {
        return waiting.size();
    }

    public List<T> waiting() {
        return List.copyOf(waiting);
    }

    public void clear() {
        waiting.clear();
        launched = false;
    }
}
