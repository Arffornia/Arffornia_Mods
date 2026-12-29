package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SplashLayoutTest {
    private static final String STRESS = "Ninety characters of MOTD to check that even a very long line never touches the hex menu!!";

    private static final String WINDOWS = """
            1920, 1080
            3840, 2160
            3440, 1440
            1280, 960
            1280, 720
            1024, 768
            854, 480
            720, 480
            640, 480
            """;
    private static final int[] WORD = { 2245, 280 };
    /** Of "MODDED MINECRAFT · SEASON 5" at its size in a large window. */
    private static final float EYEBROW_WIDTH = 440;

    private static double averageGlyphs(String s) {
        return s.length() * 0.55;
    }

    private static SplashLayout layout(String text) {
        return SplashLayout.of(text, SplashLayoutTest::averageGlyphs);
    }

    @Test
    void keepsAShortLineWholeAtFullSize() {
        SplashLayout splash = layout("Season 2 is up");

        assertEquals(List.of("Season 2 is up"), splash.lines());
        assertEquals(SplashLayout.SIZE, splash.size());
    }

    @Test
    void splitsTwoLinesAtTheMostEvenSpace() {
        assertEquals(List.of("Your factory is", "not big enough."), layout("Your factory is not big enough.").lines());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Bring snacks. The factory can wait.",
            "Vote chaque jour, la boutique s'en souvient.",
            "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx",
            STRESS })
    void staysReadableInFourLinesOfItsRoom(String motd) {
        SplashLayout splash = layout(motd);

        assertTrue(splash.lines().size() <= SplashLayout.MAX_LINES && splash.textWidth() <= SplashLayout.MAX_WIDTH + 0.01f && splash.size() >= SplashLayout.MIN_SIZE,
                splash::toString);
    }

    @ParameterizedTest
    @CsvSource(textBlock = WINDOWS)
    void keepsTheLongestLineOffTheTilesAndInsideTheWindow(int w, int h) {
        TitleLayout window = TitleLayout.of(w, h);
        SplashLayout splash = layout(STRESS);

        float[] centre = splash.centre(window, WORD, EYEBROW_WIDTH);

        float right = TitleLayout.MARGIN + (centre[0] + splash.halfWidth() - TitleLayout.MARGIN) * window.columnScale();
        float top = window.columnTop() + (centre[1] - splash.halfHeight() - window.columnTop()) * window.columnScale();
        assertTrue(right < window.menuLeft() && top > 0, () -> right + " " + window.menuLeft() + " " + top);
    }

    @ParameterizedTest
    @ValueSource(strings = { "Season 2 is up", STRESS })
    void standsOverTheEndOfTheTitle(String motd) {
        TitleLayout window = TitleLayout.of(1920, 1080);
        SplashLayout splash = layout(motd);

        float[] centre = splash.centre(window, WORD, EYEBROW_WIDTH);

        float titleTop = window.columnTop() + TitleScenery.WORD_DOWN, titleRight = TitleLayout.MARGIN + TitleScenery.wordWidth(WORD);
        assertTrue(centre[1] < titleTop && centre[0] > titleRight - 60 && centre[0] < titleRight + 20, () -> Arrays.toString(centre));
    }

    @Test
    void climbsOverTheSmallLineThatRunsUnderIt() {
        TitleLayout window = TitleLayout.of(640, 480);
        SplashLayout splash = layout("Season 2 is up");

        assertTrue(splash.centre(window, WORD, 700)[1] < splash.centre(window, WORD, EYEBROW_WIDTH)[1] - 40);
    }

    @Test
    void ignoresRepeatedSpaces() {
        assertEquals(List.of("a", "b"), SplashLayout.words("  a   b "));
    }
}
