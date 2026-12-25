package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance.Area;
import org.junit.jupiter.api.Test;

import java.util.List;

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
}
