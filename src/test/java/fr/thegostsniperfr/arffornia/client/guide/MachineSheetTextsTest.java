package fr.thegostsniperfr.arffornia.client.guide;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MachineSheetTextsTest {
    private static final Path DEFINITIONS = Path.of("src/generated/resources/data/arffornia/multiblock");

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void everyShippedMachineSaysWhatItDoesOnItsSheet(String language) throws IOException {
        JsonObject texts = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/arffornia/lang/" + language + ".json"))).getAsJsonObject();

        List<String> silent;
        try (Stream<Path> definitions = Files.list(DEFINITIONS)) {
            silent = definitions.map(file -> file.getFileName().toString().replace(".json", "")).filter(machine -> !texts.has("gui.arffornia.guide.about." + machine)).toList();
        }

        assertEquals(List.of(), silent);
    }
}
