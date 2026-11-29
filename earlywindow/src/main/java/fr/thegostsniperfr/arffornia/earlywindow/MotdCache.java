package fr.thegostsniperfr.arffornia.earlywindow;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

/**
 * The server MOTD line as the last title screen saw it, per language (spec 007 D13/D18). The title screen writes
 * {@code arffornia/motd.<en|fr>.txt}; a line written on another day is stale, because the MOTD follows the day's events.
 * Keep the files and the rule in sync with {@code fr.thegostsniperfr.arffornia.client.screen.title.MotdStore}.
 */
public final class MotdCache {
    static final String DIRECTORY = "arffornia";
    static final int MAX_LENGTH = 120;

    private MotdCache() {}

    /** {@code earlyLanguage} is {@link EarlyStrings#language()}: French for {@code fr_fr}, English otherwise. */
    public static Optional<String> read(Path gameDir, String earlyLanguage, Clock clock) {
        Path file = file(gameDir, earlyLanguage);
        try {
            LocalDate written = LocalDate.ofInstant(Files.getLastModifiedTime(file).toInstant(), clock.getZone());
            if (!written.equals(LocalDate.now(clock))) {
                return Optional.empty();
            }
            String text = Files.readString(file, StandardCharsets.UTF_8).strip();
            if (text.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    static Path file(Path gameDir, String earlyLanguage) {
        return gameDir.resolve(DIRECTORY).resolve("motd." + (earlyLanguage.startsWith("fr") ? "fr" : "en") + ".txt");
    }
}
