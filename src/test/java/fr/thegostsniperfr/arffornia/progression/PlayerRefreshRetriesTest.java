package fr.thegostsniperfr.arffornia.progression;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerRefreshRetriesTest {
    @Test
    void retryDelayDoublesFromFiveSecondsUpToFiveMinutes() {
        List<Long> delays = IntStream.of(1, 2, 3, 4, 5, 6, 7, 40).mapToObj(PlayerRefreshRetries::delayTicks).toList();

        assertEquals(List.of(100L, 200L, 400L, 800L, 1_600L, 3_200L, 6_000L, 6_000L), delays);
    }
}
