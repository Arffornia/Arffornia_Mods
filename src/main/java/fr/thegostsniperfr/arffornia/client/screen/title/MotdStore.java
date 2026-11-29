package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;

/**
 * Disk cache of the splash MOTD per language, read by the title screen at once and by the early window before Minecraft
 * starts. The MOTD changes with the day (events), so a line cached on another day (client time zone) is not shown. Same files and rule as
 * {@code fr.thegostsniperfr.arffornia.earlywindow.MotdCache}.
 */
public final class MotdStore {
    static final String DIRECTORY = "arffornia";
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Path directory;
    private final Clock clock;

    public MotdStore(Path gameDir) {
        this(gameDir, Clock.systemDefaultZone());
    }

    MotdStore(Path gameDir, Clock clock) {
        this.directory = gameDir.resolve(DIRECTORY);
        this.clock = clock;
    }

    /** {@code arffornia/motd.<en|fr>.txt}. */
    Path fileFor(String language) {
        return directory.resolve("motd." + language + ".txt");
    }

    /** Today's cached line for {@code language} (one of {@link MotdText#LANGUAGES}). */
    public Optional<String> read(String language) {
        Path file = fileFor(language);
        try {
            LocalDate written = LocalDate.ofInstant(Files.getLastModifiedTime(file).toInstant(), clock.getZone());
            if (!written.equals(LocalDate.now(clock))) return Optional.empty();
            String text = Files.readString(file, StandardCharsets.UTF_8).strip();
            return text.isEmpty() ? Optional.empty() : Optional.of(text);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** A language missing from {@code byLanguage} loses its file, so an older line from today is not shown. */
    public void write(Map<String, String> byLanguage) {
        for (String language : MotdText.LANGUAGES) {
            Path file = fileFor(language);
            String line = byLanguage.get(language);
            try {
                if (line == null) {
                    Files.deleteIfExists(file);
                } else {
                    Files.createDirectories(file.getParent());
                    Files.writeString(file, line + "\n", StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                LOGGER.warn("Cannot cache the MOTD in {}: {}", file, e.toString());
            }
        }
    }
}
