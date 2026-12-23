package fr.thegostsniperfr.arffornia.tutorial;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** A font that does not exist draws every letter as an empty box, and no other check sees it. */
class TitleFontTest {
    @ParameterizedTest
    @ValueSource(strings = {TutorialActions.TITLE_FONT, TutorialActions.SUBTITLE_FONT})
    void theFontOfATutorialTitleExists(String font) {
        assertTrue(Files.exists(Path.of("src/main/resources/assets/arffornia/font", font + ".json")), font);
    }
}
