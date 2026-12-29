package fr.thegostsniperfr.arffornia.client.gui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TextWeightTest {
    @ParameterizedTest
    @CsvSource({"ui, display", "body, label"})
    void aThinFaceGivesWayToItsHeavierSisterAtSmallSizes(String thin, String heavy) {
        assertEquals(heavy, ArfKit.family("Fer", thin, ArfKit.CAPTION));
        assertEquals(heavy, ArfKit.family("Fer", thin, ArfKit.BODY));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ui", "body", "text", "display"})
    void aTitleKeepsTheFaceItsScreenChose(String family) {
        assertEquals(family, ArfKit.family("Fonderie", family, ArfKit.TITLE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1/5", "1 / 5", "1\u202f200 / 4\u202f000"})
    void aCounterIsInTheSquareBoldFaceWhateverTheScreenAsks(String counter) {
        assertEquals("display", ArfKit.family(counter, "text_strong", ArfKit.CAPTION));
        assertEquals("display", ArfKit.family(counter, "body", ArfKit.DISPLAY));
    }

    @Test
    void aTypedLineKeepsItsFaceWhenItHappensToBeACounter() {
        assertEquals(ArfKit.family("1/", "body", ArfKit.BODY), ArfKit.family("1/5", "body", ArfKit.BODY));
    }

    @Test
    void aSentenceWithNumbersIsNoCounter() {
        assertFalse(ArfKit.isCounter("Chantier 1/3"));
        assertFalse(ArfKit.isCounter("/"));
        assertFalse(ArfKit.isCounter("1/2/3"));
    }
}
