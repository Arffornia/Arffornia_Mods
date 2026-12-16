package fr.thegostsniperfr.arffornia.client.multiblock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElevatorModelPartsTest {
    private static final String GEO = "/assets/arffornia/geo/block/space_elevator.geo.json";
    private static final String ANIMATIONS = "/assets/arffornia/animations/block/space_elevator.animation.json";

    @Test
    void everyTopLevelBoneOfTheShippedModelBelongsToABuildPhase() throws IOException {
        Map<Integer, List<String>> byPhase = topLevelBones().stream().collect(Collectors.groupingBy(ElevatorModelParts::phaseOf));

        assertEquals(Set.of(ElevatorPhases.FOUNDATION, ElevatorPhases.TOWER, ElevatorPhases.CROWN), byPhase.keySet());
    }

    @Test
    void theFoundationShowsLegsAndBayButNotTheMastOrCrown() {
        int foundation = ElevatorPhases.FOUNDATION;

        assertTrue(ElevatorModelParts.isShown("leg_se_pad", foundation, 1));
        assertTrue(ElevatorModelParts.isShown("bay", foundation, 1));
        assertFalse(ElevatorModelParts.isShown("mast", foundation, 1));
        assertFalse(ElevatorModelParts.isShown("crown", foundation, 1));
    }

    @Test
    void aFieldRingWaitsForItsStageToOpen() {
        int tower = ElevatorPhases.TOWER;

        assertTrue(ElevatorModelParts.isShown("halo_2", tower, 2));
        assertFalse(ElevatorModelParts.isShown("halo_3", tower, 2));
        assertFalse(ElevatorModelParts.isShown("halo_2", ElevatorPhases.FOUNDATION, 5));
    }

    @Test
    void theShippedAnimationsHaveEveryStateTheControllerPlays() throws IOException {
        JsonObject animations = read(ANIMATIONS).getAsJsonObject("animations");

        for (String name : List.of("unpowered", "idle", "launch", "stage_up_2", "stage_up_3", "stage_up_4", "stage_up_5")) {
            assertTrue(animations.has("animation.space_elevator." + name), "missing animation " + name);
        }
    }

    /** GeckoLib plays keyframes in file order; an unsorted track gets negative lengths (see tools/elevator/import_model.py). */
    @Test
    void everyKeyframeTrackIsInTimeOrder() throws IOException {
        List<String> unsorted = new ArrayList<>();

        read(ANIMATIONS).getAsJsonObject("animations").entrySet().forEach(animation ->
                animation.getValue().getAsJsonObject().getAsJsonObject("bones").entrySet().forEach(bone ->
                        bone.getValue().getAsJsonObject().entrySet().forEach(channel -> {
                            if (!channel.getValue().isJsonObject()) {
                                return;
                            }
                            double last = -1;
                            for (String time : channel.getValue().getAsJsonObject().keySet()) {
                                if (Double.parseDouble(time) < last) {
                                    unsorted.add(animation.getKey() + "/" + bone.getKey() + "/" + channel.getKey());
                                    return;
                                }
                                last = Double.parseDouble(time);
                            }
                        })));

        assertEquals(List.of(), unsorted);
    }

    private static List<String> topLevelBones() throws IOException {
        List<String> bones = new ArrayList<>();
        read(GEO).getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").forEach(bone -> {
            if (!bone.getAsJsonObject().has("parent")) {
                bones.add(bone.getAsJsonObject().get("name").getAsString());
            }
        });
        return bones;
    }

    private static JsonObject read(String resource) throws IOException {
        try (InputStream in = ElevatorModelPartsTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is not on the classpath");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
