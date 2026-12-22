package fr.thegostsniperfr.arffornia.launch;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LaunchBearingTest {
    @ParameterizedTest
    @CsvSource({"0,-100,0", "100,0,9", "0,100,18", "-100,0,27", "-1,-100,0", "10,-100,1"})
    void theBearingIsClockwiseFromNorthInTenDegreeSteps(double toX, double toZ, int expected) {
        assertEquals(expected, LaunchBearing.step(0, 0, toX, toZ));
    }
}
