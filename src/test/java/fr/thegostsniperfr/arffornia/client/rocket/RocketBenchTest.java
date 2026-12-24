package fr.thegostsniperfr.arffornia.client.rocket;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RocketBenchTest {
    private static RocketBench.Row row(RocketQuality level, double average, double low) {
        return new RocketBench.Row(level, average, low, 0, 0, 0, 0);
    }

    @Test
    void average_countsTimeNotRates_soSlowImagesWeigh() {
        long[] nanos = {10_000_000, 30_000_000};

        assertEquals(50, RocketBench.average(nanos, 2), 1e-6);
    }

    @Test
    void low_readsOnlyTheSlowestHundredth() {
        long[] nanos = new long[200];
        Arrays.fill(nanos, 10_000_000);
        nanos[7] = nanos[90] = 50_000_000;

        assertEquals(20, RocketBench.low(nanos, 200), 1e-6);
    }

    @Test
    void advise_picksTheHighestLevelThatStaysSmooth() {
        List<RocketBench.Row> rows = List.of(row(null, 110, 70), row(RocketQuality.SMALL, 95, 60), row(RocketQuality.MEDIUM, 75, 45), row(RocketQuality.FULL, 52, 30));

        assertEquals(RocketQuality.MEDIUM, RocketBench.advise(rows));
    }

    @Test
    void advise_picksSmall_whenEveryLevelSlowsAGameAlreadySlow() {
        List<RocketBench.Row> rows = List.of(row(null, 45, 30), row(RocketQuality.SMALL, 38, 22), row(RocketQuality.MEDIUM, 33, 18), row(RocketQuality.FULL, 25, 12));

        assertEquals(RocketQuality.SMALL, RocketBench.advise(rows));
    }

    @Test
    void advise_keepsFull_whenTheRocketCostsNothingOnASlowGame() {
        List<RocketBench.Row> rows = List.of(row(null, 45, 30), row(RocketQuality.SMALL, 45, 30), row(RocketQuality.MEDIUM, 44, 29), row(RocketQuality.FULL, 44, 28));

        assertEquals(RocketQuality.FULL, RocketBench.advise(rows));
    }
}
