package fr.thegostsniperfr.arffornia.client.screen.smelter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BatchClockTest {
    @Test
    void saysNothingBeforeItHasWatchedForASecond() {
        BatchClock clock = new BatchClock();

        clock.sample(0, 100, true);
        clock.sample(500, 150, true);

        assertEquals(-1, clock.secondsLeft());
    }

    @Test
    void givesTheTimeLeftAtTheWatchedPace() {
        BatchClock clock = new BatchClock();

        clock.sample(0, 200, true);
        clock.sample(2000, 400, true);

        assertEquals(6, clock.secondsLeft());
    }

    @Test
    void startsOverWhenANewBatchBegins() {
        BatchClock clock = new BatchClock();
        clock.sample(0, 200, true);
        clock.sample(2000, 900, true);

        clock.sample(2100, 10, true);

        assertEquals(-1, clock.secondsLeft());
    }

    @Test
    void forgetsThePaceWhenTheMachineStops() {
        BatchClock clock = new BatchClock();
        clock.sample(0, 200, true);
        clock.sample(2000, 400, true);

        clock.sample(2100, 400, false);

        assertEquals(-1, clock.secondsLeft());
    }
}
