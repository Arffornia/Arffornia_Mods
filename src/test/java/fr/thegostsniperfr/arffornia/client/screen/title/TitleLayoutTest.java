package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.thegostsniperfr.arffornia.client.screen.title.TitleLayout.Bar;
import fr.thegostsniperfr.arffornia.client.screen.title.TitleLayout.Tile;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TitleLayoutTest {
    private static final String WINDOWS = """
            1920, 1080
            2560, 1440
            3440, 1440
            2560, 1080
            1280, 960
            1024, 768
            854, 480
            640, 480
            """;

    @ParameterizedTest
    @CsvSource(textBlock = WINDOWS)
    void keepsEveryTileInsideTheWindow(int w, int h) {
        TitleLayout layout = TitleLayout.of(w, h);

        assertTrue(layout.tiles().stream().allMatch(t -> t.x() - t.w() / 2 > 0 && t.x() + t.w() / 2 < layout.width() && t.y() - t.h() / 2 > 0
                && t.y() + t.h() / 2 + TitleLayout.DEPTH * layout.unit() < layout.height()), layout::toString);
    }

    @ParameterizedTest
    @CsvSource(textBlock = WINDOWS)
    void neverPutsTheSceneSwitchUnderATile(int w, int h) {
        TitleLayout layout = TitleLayout.of(w, h);
        Bar bar = layout.bar(270, 180);

        for (float x = bar.x(); x <= bar.x() + bar.width(); x += 4) {
            assertEquals(Optional.empty(), layout.tileAt(x, bar.y()), layout::toString);
        }
    }

    @ParameterizedTest
    @CsvSource(textBlock = WINDOWS)
    void findsEachTileAtItsOwnCentreOnly(int w, int h) {
        TitleLayout layout = TitleLayout.of(w, h);

        for (Tile tile : layout.tiles()) {
            assertEquals(List.of(tile), layout.tiles().stream().filter(t -> t.contains(tile.x(), tile.y())).toList());
        }
    }

    @ParameterizedTest
    @CsvSource(textBlock = WINDOWS)
    void givesPlayTheSizeOfTheOtherTiles(int w, int h) {
        List<Tile> tiles = TitleLayout.of(w, h).tiles();

        assertEquals("play", tiles.getFirst().id());
        assertEquals(1, tiles.stream().map(t -> List.of(t.w(), t.h())).distinct().count());
    }

    @Test
    void drawsAPlatePixelOnFourScreenPixelsInFullHd() {
        assertEquals(4, TitleLayout.of(1920, 1080).texel());
    }

    @Test
    void findsTheButtonsOfTheSceneSwitch() {
        Bar bar = TitleLayout.of(1920, 1080).bar(270, 180);

        assertEquals(List.of("prev", "next", "auto"), List.of(bar.x() + 5, bar.x() + bar.h() + 275, bar.x() + bar.width() - 5).stream()
                .map(x -> bar.at(x, bar.y() + 5).orElseThrow()).toList());
        assertEquals(Optional.empty(), bar.at(bar.x() + bar.h() + 100, bar.y() + 5));
    }
}
