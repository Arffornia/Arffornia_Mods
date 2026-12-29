package fr.thegostsniperfr.arffornia.client.recap;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance.Area;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecapToastTest {
    @Test
    void aTeamNameCannotColourTheCard() {
        assertEquals("cLes Boulons reached stage 2.", RecapToast.readable("§cLes Boulons reached\n stage 2."));
    }

    @Test
    void aFrenchQuoteStaysWithItsWords() {
        assertEquals("Prochain objectif\u00A0: «\u00A0Âge du cuivre\u00A0».", RecapToast.readable("Prochain objectif : « Âge du cuivre »."));
    }

    @Test
    void theCardEndsAboveATallGoalLineOfASmallWindow() {
        assertEquals(120, RecapToast.tallest(427, 240, new Area(260, 124, 160, 56)));
    }

    @Test
    void theCardEndsAboveAGoalLineThatStartsInTheUpperHalf() {
        assertEquals(128, RecapToast.tallest(480, 270, new Area(350, 132, 126, 78)));
    }

    @Test
    void aGoalLineInAnotherCornerLeavesTheCardItsHeight() {
        assertEquals(168, RecapToast.tallest(427, 240, new Area(4, 124, 160, 56)), 0.01F);
        assertEquals(168, RecapToast.tallest(427, 240, new Area(260, 4, 160, 56)), 0.01F);
        assertEquals(168, RecapToast.tallest(427, 240, null), 0.01F);
    }
}
