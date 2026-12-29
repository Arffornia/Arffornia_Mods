package fr.thegostsniperfr.arffornia.client.gui.lint;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SplitWordsTest {
    @Test
    void aWordOverTwoLinesIsReportedWhole() {
        assertEquals(List.of("combustible"), GuiLint.splitWords("et du combustible", List.of("et du", "combustibl", "e")));
    }

    @Test
    void aSentenceBrokenAtItsSpacesIsFine() {
        assertEquals(List.of(), GuiLint.splitWords("Mets du combustible dans le foyer", List.of("Mets du", "combustible", "dans le foyer")));
    }

    @Test
    void aBreakAfterAHyphenIsFine() {
        assertEquals(List.of(), GuiLint.splitWords("un demi-bloc", List.of("un demi-", "bloc")));
    }
}
