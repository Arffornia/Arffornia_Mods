package fr.thegostsniperfr.arffornia.trigger;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A trigger published and not listed hides every quest that uses it; one listed and never published makes a quest nobody can finish. */
class TriggerFieldsTest {
    private static final Path SOURCES = Path.of("src/main/java/fr/thegostsniperfr/arffornia");
    private static final Pattern PUBLISHED = Pattern.compile("TriggerEvent\\.of\\((?:\"([a-z_]+)\"|(?:StationEvents\\.)?STATION_LEFT)");

    @Test
    void listsExactlyTheTriggersTheModPublishes() throws IOException {
        Set<String> published = new TreeSet<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java") && !f.toString().contains("gametest")).toList()) {
                Matcher matcher = PUBLISHED.matcher(Files.readString(file));
                while (matcher.find()) {
                    published.add(matcher.group(1) == null ? "station_left" : matcher.group(1));
                }
            }
        }

        assertEquals(published, new TreeSet<>(TriggerFields.PUBLISHED.keySet()));
    }
}
