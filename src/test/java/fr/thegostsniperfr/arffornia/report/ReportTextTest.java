package fr.thegostsniperfr.arffornia.report;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ReportTextTest {
    @Test
    void refusesASentenceThatSaysNothing() {
        for (String text : List.of("", "  a ", ".....", "\u0000\u0000\u0000\u0000")) {
            assertNull(ReportText.message(text), text);
        }
        assertNull(ReportText.message("a".repeat(ReportText.MAX_MESSAGE + 1)));
    }

    @Test
    void removesControlCharactersFromTheSentence() {
        assertEquals("Broken door", ReportText.message(" Bro\u0000ken\u202E door\n"));
    }

    @Test
    void keepsAJoinedEmojiWhole() {
        assertEquals("ok \uD83D\uDC69\u200D\uD83D\uDE80", ReportText.message("ok \uD83D\uDC69\u200D\uD83D\uDE80"));
    }

    @Test
    void cutsAndDropsErrorLines() {
        assertEquals(List.of("a".repeat(ReportText.MAX_ERROR_LINE)), ReportText.errorLines(List.of("a".repeat(999), " ", "\u0000")));
        assertEquals(ReportText.MAX_ERROR_LINES, ReportText.errorLines(Collections.nCopies(50, "boom")).size());
    }

    @Test
    void keepsOnlyAVersionThatLooksLikeOne() {
        assertEquals("5.2.0-beta.7", ReportText.version("5.2.0-beta.7"));
        assertNull(ReportText.version("<script>"));
        assertNull(ReportText.version(""));
    }
}
