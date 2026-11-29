package fr.thegostsniperfr.arffornia.earlywindow;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArfforniaEarlyWindowTest {
    @Test
    void fmlDisplayWindowStillHasEveryFieldTheProviderReplaces() {
        for (String name : ArfforniaEarlyWindow.requiredFields()) {
            assertDoesNotThrow(() -> DisplayWindow.class.getDeclaredField(name), name);
        }
    }

    @Test
    void fmlDisplayWindowStillPaintsThroughRenderThreadFunc() {
        assertDoesNotThrow(() -> DisplayWindow.class.getDeclaredMethod("renderThreadFunc"));
    }

    @Test
    void isRegisteredAsAnImmediateWindowProviderService() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/META-INF/services/net.neoforged.neoforgespi.earlywindow.ImmediateWindowProvider")) {
            assertEquals(ArfforniaEarlyWindow.class.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    @Test
    void answersToTheNameShippedInFmlToml() {
        assertEquals("arffornia", new ArfforniaEarlyWindow().name());
    }

    private static final Clock NOV_29 = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);

    private static Path cache(Path dir, String language, String text, String writtenAt) throws IOException {
        Path file = MotdCache.file(dir, language);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        Files.setLastModifiedTime(file, FileTime.from(Instant.parse(writtenAt)));
        return file;
    }

    @Test
    void usesTodaysCachedMotdInTheWindowLanguage(@TempDir Path dir) throws IOException {
        cache(dir, "en_us", "  Your factory is not big enough. Yet.\n", "2026-11-29T08:00:00Z");
        cache(dir, "fr_fr", "Ton usine est trop petite. Pour l'instant.\n", "2026-11-29T08:00:00Z");

        assertEquals("Ton usine est trop petite. Pour l'instant.", MotdCache.read(dir, "fr_fr", NOV_29).orElseThrow());
    }

    @Test
    void readsTheEnglishLineForAnyOtherLanguage(@TempDir Path dir) throws IOException {
        cache(dir, "en_us", "Your factory is not big enough. Yet.", "2026-11-29T08:00:00Z");

        assertEquals("Your factory is not big enough. Yet.", MotdCache.read(dir, "de_de", NOV_29).orElseThrow());
    }

    @Test
    void ignoresAMotdCachedOnAnotherDay(@TempDir Path dir) throws IOException {
        cache(dir, "en_us", "Snow golems are on duty.", "2026-11-28T22:00:00Z");

        assertEquals(Optional.empty(), MotdCache.read(dir, "en_us", NOV_29));
    }

    @Test
    void sharesItsFilesWithTheTitleScreen(@TempDir Path dir) {
        assertEquals(dir.resolve("arffornia/motd.fr.txt"), MotdCache.file(dir, "fr_fr"));
    }

    @Test
    void hasNoMotdOnFirstLaunch(@TempDir Path dir) {
        assertEquals(Optional.empty(), MotdCache.read(dir, "en_us", NOV_29));
    }
}
