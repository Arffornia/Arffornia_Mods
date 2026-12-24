package fr.thegostsniperfr.arffornia.client.report;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextLinesTest {
    private static List<String> wrap(String text, int max) {
        return TextLines.wrap(text, max, String::length).stream().map(line -> text.substring(line.start(), line.end())).toList();
    }

    @Test
    void breaksAtTheLastSpaceThatFits() {
        assertEquals(List.of("one two ", "three"), wrap("one two three", 8));
    }

    @Test
    void cutsAWordLongerThanTheLine() {
        assertEquals(List.of("abcd", "efgh", "ij"), wrap("abcdefghij", 4));
    }

    @Test
    void anEmptyTextHasOneLineForTheCaret() {
        assertEquals(List.of(""), wrap("", 4));
    }

    @Test
    void aPasteKeepsItsWordsApartAndFillsTheRoomLeft() {
        assertEquals("one two", TextLines.pasted("one\ntwo", 50));
        assertEquals("one", TextLines.pasted("one\ntwo", 3));
        assertEquals("", TextLines.pasted("one", 0));
    }

    @Test
    void theCaretAtALineStartIsOnThatLine() {
        List<TextLines.Line> lines = TextLines.wrap("one two three", 8, String::length);

        assertEquals(List.of(0, 1, 1), List.of(TextLines.lineOf(lines, 7), TextLines.lineOf(lines, 8), TextLines.lineOf(lines, 13)));
    }

    @Test
    void theLastCaretOfARowStaysOnThatRow() {
        List<TextLines.Line> lines = TextLines.wrap("one two three", 8, String::length);

        assertEquals(0, TextLines.lineOf(lines, TextLines.lastCaret(lines, 0)));
        assertEquals(13, TextLines.lastCaret(lines, 1));
    }
}
