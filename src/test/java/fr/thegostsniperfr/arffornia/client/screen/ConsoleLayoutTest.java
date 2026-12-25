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
        assertTrue(ConsoleLayout.fit(width, height).listRows(ConsoleLayout.ROW, 0) >= 3);
    }

    @ParameterizedTest
    @CsvSource(textBlock = SCREENS)
    void aListOfFourItemsShowsAllFour(int width, int height) {
        assertEquals(4, ConsoleLayout.fit(width, height).rows(4, 23, true).visible());
    }

    @ParameterizedTest
    @CsvSource(textBlock = SCREENS)
    void aGoalOfTwoItemsStaysWholeUnderTheModulesLine(int width, int height) {
        ConsoleLayout layout = ConsoleLayout.fit(width, height).below(21);

        assertEquals(2, layout.rows(2, 0, true).visible());
        assertTrue(layout.listY() + 2 * ConsoleLayout.DENSE_ROW <= layout.main().bottom(), layout.main().toString());
    }

    @ParameterizedTest
    @CsvSource(textBlock = SCREENS)
    void aListTooLongLeavesRoomToSayHowManyMoreThereAre(int width, int height) {
        assertSaysHowManyMore(width, height, true);
        assertSaysHowManyMore(width, height, false);
    }

    private static void assertSaysHowManyMore(int width, int height, boolean canTighten) {
        ConsoleLayout layout = ConsoleLayout.fit(width, height);
        int bottom = layout.compact() ? layout.main().bottom() : layout.secondary().y();

        ConsoleLayout.Rows rows = layout.rows(200, 0, canTighten);

        assertTrue(rows.visible() < 200 && layout.listY() + rows.visible() * rows.height() + ConsoleLayout.MORE_LINE <= bottom, rows.toString());
    }
}
