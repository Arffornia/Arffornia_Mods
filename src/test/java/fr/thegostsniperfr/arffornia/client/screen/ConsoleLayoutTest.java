package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.MachineFrame.Rect;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleLayoutTest {
    private static final String SCREENS = "320, 240\n427, 240\n480, 270\n640, 360\n960, 540\n1920, 1080";

    private static boolean overlap(Rect a, Rect b) {
        return a.x() < b.right() && b.x() < a.right() && a.y() < b.bottom() && b.y() < a.bottom();
    }

    @ParameterizedTest
    @CsvSource(textBlock = SCREENS)
    void theWholePanelFitsTheScreen(int width, int height) {
        ConsoleLayout layout = ConsoleLayout.fit(width, height);

        assertTrue(layout.width() <= width && layout.height() <= height, layout.width() + " x " + layout.height());
    }

    @ParameterizedTest
    @CsvSource(textBlock = SCREENS)
    void theCardsDoNotOverlapAndStayInTheBody(int width, int height) {
        ConsoleLayout layout = ConsoleLayout.fit(width, height);
        List<Rect> cards = Stream.of(layout.side(), layout.view(), layout.main(), layout.strip()).filter(card -> card != null).toList();

        List<Rect> wrong = cards.stream().filter(card -> card.x() < 0 || card.right() > layout.width() || card.bottom() > layout.bodyHeight()
                || cards.stream().anyMatch(other -> other != card && overlap(card, other))).toList();

        assertEquals(List.of(), wrong);
    }

    @ParameterizedTest
    @CsvSource(textBlock = SCREENS)
    void aGoalOfThreeItemsNeedsNoScrolling(int width, int height) {
        assertTrue(ConsoleLayout.fit(width, height).listRows(ConsoleLayout.ROW) >= 3);
    }
}
