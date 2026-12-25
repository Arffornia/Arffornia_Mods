package fr.thegostsniperfr.arffornia.trigger;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NightTest {
    /** Monsters come out from about 13000: the warning leaves time to dig. */
    @ParameterizedTest
    @CsvSource({"1000, false", "11000, false", "12000, true", "18000, true", "22500, false", "36000, true", "49000, false"})
    void warnsFromDuskUntilMonstersStopComingOut(long dayTime, boolean isNight) {
        assertEquals(isNight, TriggerEvents.isNight(dayTime));
    }
}
