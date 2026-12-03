package fr.thegostsniperfr.arffornia.gametest;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The one source of ids for what GameTests store in the shared server: progressions, recipe and milestone keys,
 * rewards. Tests of every batch draw from it, so two tests never get the same id; never seed a counter of your own.
 */
public final class GameTestIds {
    private static final AtomicInteger NEXT = new AtomicInteger(10_000);

    private GameTestIds() {
    }

    public static int next() {
        return NEXT.getAndIncrement();
    }
}
