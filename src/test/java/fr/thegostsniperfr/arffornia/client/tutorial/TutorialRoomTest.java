package fr.thegostsniperfr.arffornia.client.tutorial;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How much of the screen the tutorial's panels take. */
class TutorialRoomTest {
    /** A 1920 x 1080 window at GUI scale 3. */
    private static final int SCREEN = 640 * 360;

    @Test
    void aTipOfThreeLinesTakesLessThanFourPercentOfTheScreen() {
        double share = TipToast.MAX_WIDTH * TipToast.height(3) / (double) SCREEN;

        assertTrue(share < 0.04, "share of the screen: " + share);
    }

    @ParameterizedTest
    @CsvSource({"696, 3, 224", "1200, 3, 236", "420, 3, 132"})
    void theTrackerBesideAScreenTakesItsWholeColumnUpToAReadableWidth(int room, int scale, int expected) {
        assertEquals(expected, TutorialHud.columnWidth(room, scale));
    }
}
