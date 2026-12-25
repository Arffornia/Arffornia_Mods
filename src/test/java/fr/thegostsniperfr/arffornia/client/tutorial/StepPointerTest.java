package fr.thegostsniperfr.arffornia.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StepPointerTest {
    @Test
    void theFrameClosesInOnThePanelEachRound() {
        assertEquals(TutorialHud.POINT_FROM, TutorialHud.pointerGap(0));
        assertEquals(0, TutorialHud.pointerGap(TutorialHud.POINT_ROUND_MS - 1));
        assertEquals(TutorialHud.POINT_FROM, TutorialHud.pointerGap(TutorialHud.POINT_ROUND_MS));
    }

    @Test
    void theFrameGoesAwayByItself() {
        assertEquals(-1, TutorialHud.pointerGap(TutorialHud.POINT_ROUNDS * TutorialHud.POINT_ROUND_MS));
    }
}
