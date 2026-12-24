package fr.thegostsniperfr.arffornia.earlywindow;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
                "gui.arffornia.loading.stage.ready", "gui.arffornia.brand.eyebrow", "gui.arffornia.title.disclaimer" }) {
            org.junit.jupiter.api.Assertions.assertNotEquals(en.get(key, "5"), fr.get(key, "5"), key);
        }
    }

    @Test
    void formatsTheEyebrowWithTheBuildSeason() {
        assertEquals("MODDED MINECRAFT · SEASON 5", EarlyStrings.forLanguage("en_us").get("gui.arffornia.brand.eyebrow", EarlyStrings.season()));
    }

    @Test
    void writesThePercentAsTheLanguageDoes() {
        assertEquals("7%", EarlyStrings.forLanguage("en_us").get("gui.arffornia.loading.percent", 7));
        assertEquals("7\u00a0%", EarlyStrings.forLanguage("fr_fr").get("gui.arffornia.loading.percent", 7));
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
