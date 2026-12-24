package fr.thegostsniperfr.arffornia.multiblock;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineModelsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/arffornia");

    @ParameterizedTest
    @ValueSource(strings = {"block/smelter", "block/assembler", "gui/smelter"})
    void everyBoneAClipMovesIsInTheModel(String model) throws IOException {
        Set<String> moved = new TreeSet<>();
        clips(model).values().forEach(clip -> moved.addAll(clip.getAsJsonObject().getAsJsonObject("bones").keySet()));

        moved.removeAll(bones(model));

        assertEquals(Set.of(), moved);
    }

    @ParameterizedTest
    @CsvSource({"smelter, ore_belt", "smelter, ore_ride", "smelter, heat_needle", "smelter, tap_valve_wheel",
            "assembler, in_belt", "assembler, steam_needle", "assembler, tar_valve_wheel"})
    void thePartMovesWhileTheMachineWorks(String machine, String bone) throws IOException {
        assertTrue(moves(machine, "working", bone));
    }

    @ParameterizedTest
    @CsvSource({"smelter, idle, ore_belt", "smelter, stop, ore_belt", "smelter, blocked, ore_belt", "smelter, jam, ore_belt", "smelter, blocked, tap_valve_wheel",
            "assembler, idle, in_belt", "assembler, stop, in_belt", "assembler, idle, tar_valve_wheel"})
    void thePartStandsStillOnceTheMachineStops(String machine, String clip, String bone) throws IOException {
        assertTrue(!moves(machine, clip, bone));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ore_belt", "ore_ride", "tap_valve_wheel"})
    void theScreenOfTheSmelterMovesThePartToo(String bone) throws IOException {
        assertTrue(moves(clips("gui/smelter").get("animation.smelter_cutaway.working"), bone));
    }

    private static boolean moves(String machine, String clip, String bone) throws IOException {
        return moves(clips("block/" + machine).get("animation." + machine + "." + clip), bone);
    }

    private static boolean moves(JsonElement clip, String bone) {
        JsonObject tracks = clip.getAsJsonObject().getAsJsonObject("bones").getAsJsonObject(bone);
        return tracks != null && tracks.entrySet().stream().anyMatch(track -> new HashSet<>(track.getValue().getAsJsonObject().asMap().values()).size() > 1);
    }

    private static Map<String, JsonElement> clips(String model) throws IOException {
        return read("animations/" + model + ".animation.json").getAsJsonObject("animations").asMap();
    }

    private static Set<String> bones(String model) throws IOException {
        return read("geo/" + model + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").asList().stream()
                .map(bone -> bone.getAsJsonObject().get("name").getAsString()).collect(Collectors.toSet());
    }

    private static JsonObject read(String file) throws IOException {
        return JsonParser.parseString(Files.readString(ASSETS.resolve(file))).getAsJsonObject();
    }
}
