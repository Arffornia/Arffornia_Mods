package fr.thegostsniperfr.arffornia.earlywindow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EarlyStringsTest {
    @Test
    void readsTheLanguageFromOptionsTxt(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("options.txt"), "version:3955\nlang:fr_fr\n");

        var strings = EarlyStrings.forGameDir(dir);

        assertEquals("Chargement des mods", strings.get("gui.arffornia.loading.stage.mods"));
    }

    @Test
    void fallsBackToEnglishWithoutOptionsTxt(@TempDir Path dir) {
        var strings = EarlyStrings.forGameDir(dir);

        assertEquals("en_us", strings.language());
    }

    @Test
    void fallsBackToEnglishForALanguageWithoutStrings() {
        var strings = EarlyStrings.forLanguage("de_de");

        assertEquals("Loading mods", strings.get("gui.arffornia.loading.stage.mods"));
    }

    @Test
    void everyEnglishKeyHasAFrenchValue() {
        var en = EarlyStrings.forLanguage("en_us");
        var fr = EarlyStrings.forLanguage("fr_fr");

        for (String key : new String[] { "gui.arffornia.loading.stage.boot", "gui.arffornia.loading.stage.discovery",
                "gui.arffornia.loading.stage.registries", "gui.arffornia.loading.stage.resources",
                "gui.arffornia.loading.stage.ready", "gui.arffornia.brand.eyebrow", "gui.arffornia.title.disclaimer", "gui.arffornia.title.tagline" }) {
            assertNotEquals(en.get(key, "5"), fr.get(key, "5"), key);
        }
    }

    @Test
    void formatsTheEyebrowWithTheBuildSeason() {
        assertEquals("MODDED MINECRAFT · SEASON 5", EarlyStrings.forLanguage("en_us").get("gui.arffornia.brand.eyebrow", EarlyStrings.season()));
    }

    @ParameterizedTest
    @ValueSource(strings = { "en_us", "fr_fr" })
    void writesTheTwoSentencesOfTheDisclaimerInNormalCase(String language) {
        String disclaimer = EarlyStrings.forLanguage(language).get("gui.arffornia.title.disclaimer");

        assertEquals(2, disclaimer.split("\\. ").length, disclaimer);
        assertNotEquals(disclaimer.toUpperCase(Locale.ROOT), disclaimer);
    }

    @Test
    void hasEveryCharacterOfItsStringsInItsAlphabet() {
        var fr = EarlyStrings.forLanguage("fr_fr");
        int[] alphabet = fr.alphabet("ŒUVRE");

        for (int cp : (fr.get("gui.arffornia.loading.stage.boot") + "Œ0 ").codePoints().toArray()) {
            org.junit.jupiter.api.Assertions.assertTrue(java.util.Arrays.binarySearch(alphabet, cp) >= 0, Character.toString(cp));
        }
    }
}
