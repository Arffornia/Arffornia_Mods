package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SplashLayoutTest {
    /** The free area on the title screen: right of the wordmark (about x 945) to x 1300, y 60 to 336. */
    private static final float FREE_W = 1300 - 959, FREE_H = 336 - 60;
    private static final String STRESS = "Ninety characters of MOTD to check that even a very long line never touches the hex menu!!";

    private static int sixPixelGlyphs(String s) {
        return s.length() * 6;
    }

    @Test
    void keepsShortMotdsOnOneLine() {
        assertEquals(List.of("Season 2 is live"), SplashLayout.layout("Season 2 is live", SplashLayoutTest::sixPixelGlyphs, 0, FREE_W, FREE_H).lines());
    }

    @Test
    void splitsTwoLinesAtTheMostEvenSpace() {
        assertEquals(List.of("Your factory is not", "big enough. Yet."),
                SplashLayout.lines("Your factory is not big enough. Yet.", 2, SplashLayoutTest::sixPixelGlyphs));
    }

    @Test
    void splitsThreeLinesWithTheNarrowestWidestLine() {
        assertEquals(List.of("aaa bbb", "ccc ddd", "eee fff"), SplashLayout.lines("aaa bbb ccc ddd eee fff", 3, SplashLayoutTest::sixPixelGlyphs));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Bring snacks. The factory can wait.",
            "Creepers have feelings. Explosive ones.",
            "Vote chaque jour, la boutique s'en souvient.",
            "Test de la saison 2 ce soir, viens à plusieurs !",
            STRESS })
    void fitsTheFreeAreaAtThePeakOfThePulse(String motd) {
        var layout = SplashLayout.layout(motd, SplashLayoutTest::sixPixelGlyphs, 0, FREE_W, FREE_H);

        assertTrue(layout.width() <= FREE_W + 0.01f && layout.height() <= FREE_H + 0.01f,
                () -> motd + " takes " + layout.width() + "x" + layout.height());
    }

    @Test
    void staysReadableForANinetyCharacterLine() {
        var layout = SplashLayout.layout(STRESS, SplashLayoutTest::sixPixelGlyphs, 0, FREE_W, FREE_H);

        assertTrue(SplashLayout.GLYPH_HEIGHT * layout.scale() >= 13, () -> "glyphs " + SplashLayout.GLYPH_HEIGHT * layout.scale() + " px");
    }

    @Test
    void neverGetsWiderThan380DesignPixels() {
        var layout = SplashLayout.layout("Season 2 is live", SplashLayoutTest::sixPixelGlyphs, 0, 2000, 2000);

        assertTrue(96 * layout.scale() <= SplashLayout.MAX_WIDTH + 0.01f, () -> "width " + 96 * layout.scale());
    }

    @Test
    void cutsAWordTooLongToWrap() {
        var layout = SplashLayout.layout("x".repeat(90), SplashLayoutTest::sixPixelGlyphs, 0, FREE_W, FREE_H);

        assertTrue(SplashLayout.GLYPH_HEIGHT * layout.scale() >= 13, () -> layout.lines() + " glyphs " + SplashLayout.GLYPH_HEIGHT * layout.scale());
    }

    @Test
    void ignoresRepeatedSpaces() {
        assertEquals(List.of("a", "b"), SplashLayout.words("  a   b "));
    }

    @Test
    void pulsesBetweenVanillaBounds() {
        assertEquals(1.8f, SplashLayout.pulse(0), 1e-4);
        assertEquals(1.7f, SplashLayout.pulse(250), 1e-4);
    }
}
