package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterLayout.Rect;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmelterLayoutTest {
    private static List<Rect> cards(SmelterLayout layout) {
        List<Rect> cards = new ArrayList<>(List.of(layout.ore(), layout.hearth(), layout.redstone(), layout.view(), layout.strip(), layout.output(),
                layout.smelt()));
        if (layout.tar() != null) {
            cards.add(layout.tar());
        }
        return cards;
    }

    @ParameterizedTest
    @CsvSource({"320, 240, true", "320, 240, false", "427, 240, true", "480, 270, true", "640, 360, true", "640, 360, false", "960, 540, true"})
    void theScreenFitsTheWindow(int screenW, int screenH, boolean tank) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, tank);

        assertTrue(layout.width() <= screenW && layout.height() <= screenH, layout.width() + "x" + layout.height() + " in " + screenW + "x" + screenH);
    }

    @ParameterizedTest
    @CsvSource({"320, 240, true", "427, 240, false", "480, 270, true", "480, 270, false", "640, 360, true", "640, 360, false"})
    void noTwoCardsOverlapAndAllSitInTheBody(int screenW, int screenH, boolean tank) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, tank);
        List<Rect> cards = cards(layout);

        for (Rect card : cards) {
            assertTrue(card.x() >= 4 && card.right() <= layout.width() - 4 && card.y() >= layout.header() && card.bottom() <= layout.bodyHeight() - 6,
                    card + " in the body");
            for (Rect other : cards) {
                boolean overlap = card != other && card.x() < other.right() && other.x() < card.right() && card.y() < other.bottom() && other.y() < card.bottom();
                assertFalse(overlap, card + " overlaps " + other);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"320, 240, true", "480, 270, true", "480, 270, false", "640, 360, true", "640, 360, false"})
    void bothColumnsEndLevelWithTheBathStrip(int screenW, int screenH, boolean tank) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, tank);

        assertEquals(layout.strip().bottom(), layout.redstone().bottom());
        assertEquals(layout.strip().bottom(), layout.smelt().bottom());
    }

    @ParameterizedTest
    @CsvSource({"320, 240", "640, 360"})
    void theInventoryFitsItsDrawer(int screenW, int screenH) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, true);

        assertTrue(layout.inventoryX() + 9 * SmelterLayout.SLOT <= layout.drawer().right() - 6);
        assertTrue(layout.hotbarY() + SmelterLayout.SLOT <= layout.drawer().bottom() - 2);
    }

    @ParameterizedTest
    @CsvSource({"427, 240", "480, 270", "640, 360"})
    void theScreenLeavesTheCornerIconsUncoveredWhenTheWindowHasRoom(int screenW, int screenH) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, true);

        assertTrue(screenH - layout.height() >= 34 || screenW - layout.width() >= 76, layout.width() + "x" + layout.height());
    }

    @ParameterizedTest
    @CsvSource({"480, 270, true", "480, 270, false"})
    void compactCardsKeepALabelRowWhenTheBodyHasRoom(int screenW, int screenH, boolean tank) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, tank);

        assertTrue(layout.compact() && layout.labelRow() == SmelterLayout.COMPACT_LABEL_ROW, layout.bodyHeight() + " px body");
    }

    @ParameterizedTest
    @CsvSource({"320, 240, true", "320, 240, false", "427, 240, true"})
    void aWindowOnly240HighDropsTheLabelRowToKeepItsCardsWhole(int screenW, int screenH, boolean tank) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, tank);

        assertEquals(0, layout.labelRow());
    }

    @ParameterizedTest
    @CsvSource({"320, 240, true", "427, 240, false", "480, 270, true", "480, 270, false", "640, 360, false"})
    void theFireboxAlwaysShowsItsFuelBarInsideItsCard(int screenW, int screenH, boolean tank) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, tank);

        Rect bar = layout.fuelBar();

        assertTrue(bar.w() >= 20 && bar.x() > layout.hearth().x() && bar.right() < layout.hearth().right() - 1
                && bar.y() > layout.hearth().y() && bar.bottom() < layout.hearth().bottom() - 1, bar + " in " + layout.hearth());
    }

    @ParameterizedTest
    @CsvSource({"427, 240, false", "480, 270, true", "480, 270, false", "640, 360, false"})
    void theRecipesButtonKeepsClearOfTheStripsEdges(int screenW, int screenH, boolean tank) {
        SmelterLayout layout = SmelterLayout.fit(screenW, screenH, tank);

        assertTrue(layout.strip().h() - layout.recipesHeight() >= 6, layout.strip() + ", button " + layout.recipesHeight());
    }
}
