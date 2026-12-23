package fr.thegostsniperfr.arffornia.client.keys;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The keys a newcomer is shown exist in the pack, are set by default and say what they are for. */
class BeginnerKeysTest {
    @Test
    void everyBeginnerKeyIsSetInThePack() throws IOException {
        List<PackKeys.Binding> pack = PackKeys.parseSnapshot(Files.readAllLines(Path.of("src/test/resources/keys/pack-keys.txt")));

        List<String> missing = BeginnerKeys.NAMES.stream()
                .filter(name -> pack.stream().noneMatch(binding -> binding.name().equals(name) && binding.isBound())).toList();

        assertEquals(List.of(), missing);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void everyBeginnerKeySaysWhatItIsFor(String code) throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/arffornia/lang/" + code + ".json"))).getAsJsonObject();

        List<String> silent = BeginnerKeys.NAMES.stream().filter(name -> !lang.has("gui.arffornia.keys." + name + ".use")).toList();

        assertEquals(List.of(), silent);
    }
}
