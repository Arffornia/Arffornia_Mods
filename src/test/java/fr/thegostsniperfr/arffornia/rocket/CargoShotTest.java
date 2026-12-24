package fr.thegostsniperfr.arffornia.rocket;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CargoShotTest {
    @Test
    void aPalletStaysOnTheQuayUntilItsEngineIsWarm() {
        assertEquals(0, CargoShot.height(CargoShot.WARM));
        assertTrue(CargoShot.flame(CargoShot.WARM) > 0.5);
    }

    @Test
    void aPalletOnlyEverRisesAndIsFarAboveTheTowerWhenItVanishes() {
        double before = 0;
        for (double since = CargoShot.WARM + 0.1; since < CargoShot.GONE; since += 0.1) {
            double height = CargoShot.height(since);
            assertTrue(height > before, "at " + since);
            before = height;
        }
        assertTrue(before > 100, "got " + before);
    }

    @Test
    void theLastPalletIsBackWhenTheShotEnds() {
        assertEquals(CargoShot.GONE + 1.2, CargoShot.since(CargoShot.end(2), 1), 1e-9);
    }
}
