package fr.thegostsniperfr.arffornia.station;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchQueueTest {
    @Test
    void launchesLeaveOneIntervalApartInOrder() {
        LaunchQueue<String> queue = new LaunchQueue<>(8, 80);
        queue.offer("a");
        queue.offer("b");

        Optional<String> first = queue.poll(100);
        Optional<String> tooSoon = queue.poll(179);
        Optional<String> second = queue.poll(180);

        assertEquals(Optional.of("a"), first);
        assertTrue(tooSoon.isEmpty());
        assertEquals(Optional.of("b"), second);
    }

    @Test
    void aFullQueueDropsTheExtraLaunches() {
        LaunchQueue<Integer> queue = new LaunchQueue<>(8, 80);
        for (int i = 0; i < 8; i++) {
            assertTrue(queue.offer(i));
        }

        boolean ninth = queue.offer(8);

        assertFalse(ninth);
        assertEquals(8, queue.size());
    }
}
