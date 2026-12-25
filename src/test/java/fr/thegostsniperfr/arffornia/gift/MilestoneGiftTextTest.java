package fr.thegostsniperfr.arffornia.gift;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MilestoneGiftTextTest {
    private static final Path GIFTS = Path.of("src/main/resources/data/arffornia/arffornia/milestone_gift");
    /** The team card drops what does not fit in 7 lines: the 129 characters of a first French text lost their last word. */
    private static final int LONGEST = 115;

    @Test
    void giftTextFitsOnTheTeamCard() throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(GIFTS)) {
            files = list.filter(file -> file.toString().endsWith(".json")).toList();
        }

        assertFalse(files.isEmpty());
        for (Path file : files) {
            JsonObject text = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("text");
            text.entrySet().forEach(entry -> assertTrue(entry.getValue().getAsString().length() <= LONGEST,
                    file.getFileName() + " " + entry.getKey() + ": " + entry.getValue().getAsString().length() + " characters, " + LONGEST + " at most"));
        }
    }
}
