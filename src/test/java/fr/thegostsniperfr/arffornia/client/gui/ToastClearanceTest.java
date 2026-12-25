package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance.Area;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToastClearanceTest {
    private static final Area GOAL_LINE = new Area(290, 133, 130, 45), GIFT = new Area(300, 0, 127, 150), SHORT_CARD = new Area(300, 0, 127, 60);

    @Test
    void aCardOverTheGoalLineCoversIt() {
        assertTrue(ToastClearance.covers(List.of(SHORT_CARD, GIFT), 0, GOAL_LINE));
    }

    @Test
    void aCardAboveTheGoalLineLeavesItInSight() {
        assertFalse(ToastClearance.covers(List.of(SHORT_CARD), 0, GOAL_LINE));
    }

    @Test
    void theGoalLineIsBackOnceTheCardIsGone() {
        assertFalse(ToastClearance.covers(List.of(GIFT), 1_000, GOAL_LINE));
    }

    @Test
    void aLaunchStripUnderACardStandsBesideItUntilTheCardIsGone() {
        Area strip = new Area(112, 3, 96, 58), card = new Area(192, 0, 128, 138);

        assertEquals(94, ToastClearance.besideCards(List.of(card), 0, strip));
        assertEquals(112, ToastClearance.besideCards(List.of(card), 1_000, strip));
    }

    @Test
    void aLaunchStripBesideACardStaysInTheMiddle() {
        assertEquals(192, ToastClearance.besideCards(List.of(new Area(352, 0, 128, 138)), 0, new Area(192, 3, 96, 58)));
    }
}
