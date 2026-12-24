package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SplashLayoutTest {
    private static final String STRESS = "Ninety characters of MOTD to check that even a very long line never touches the hex menu!!";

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

    @Test
    void dropsLongerTextFurtherUnderTheTitle() {
        assertTrue(layout(STRESS).drop() > layout("Season 2 is up").drop());
    }

    @Test
    void ignoresRepeatedSpaces() {
        assertEquals(List.of("a", "b"), SplashLayout.words("  a   b "));
    }
}
