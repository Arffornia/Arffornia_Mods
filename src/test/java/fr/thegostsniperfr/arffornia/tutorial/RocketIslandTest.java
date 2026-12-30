package fr.thegostsniperfr.arffornia.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RocketIslandTest {
    @Test
    void theNextWalkOpensFiveMinutesAfterTheLastOneBegan() {
        long began = 1_000;

        assertEquals(300, RocketIsland.secondsToWait(began, began));
        assertEquals(1, RocketIsland.secondsToWait(began, began + 5 * 60 * 20 - 1));
        assertEquals(0, RocketIsland.secondsToWait(began, began + 5 * 60 * 20));
    }
}
