package fr.thegostsniperfr.arffornia.client.recap;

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
}
