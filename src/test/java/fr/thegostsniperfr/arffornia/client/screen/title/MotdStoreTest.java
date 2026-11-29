package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MotdStoreTest {
    private static final Clock NOV_29 = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void readsBackEachLanguageWrittenToday(@TempDir Path dir) {
        MotdStore store = new MotdStore(dir, NOV_29);
        store.write(Map.of("en", "Do not dig straight down.", "fr", "Ne creuse pas tout droit."));
        // Real file times are "now"; pin them to the fixed day.
        touch(store.fileFor("en"), "2026-11-29T09:00:00Z");
        touch(store.fileFor("fr"), "2026-11-29T09:00:00Z");

        assertEquals(Optional.of("Ne creuse pas tout droit."), store.read("fr"));
    }

    @Test
    void forgetsALineCachedYesterday(@TempDir Path dir) {
        MotdStore store = new MotdStore(dir, NOV_29);
        store.write(Map.of("en", "Snow golems are on duty."));
        touch(store.fileFor("en"), "2026-11-28T23:30:00Z");

        assertEquals(Optional.empty(), store.read("en"));
    }

    @Test
    void dropsTheLineOfALanguageThePingNoLongerHas(@TempDir Path dir) {
        MotdStore store = new MotdStore(dir);
        store.write(Map.of("en", "Old", "fr", "Ancien"));

        store.write(Map.of("en", "New"));

        assertEquals(false, Files.exists(store.fileFor("fr")));
    }

    @Test
    void sharesItsFilesWithTheEarlyWindow(@TempDir Path dir) {
        assertEquals(dir.resolve("arffornia/motd.fr.txt"), new MotdStore(dir).fileFor("fr"));
    }

    private static void touch(Path file, String instant) {
        try {
            Files.setLastModifiedTime(file, FileTime.from(Instant.parse(instant)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
