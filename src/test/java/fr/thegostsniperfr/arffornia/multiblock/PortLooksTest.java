package fr.thegostsniperfr.arffornia.multiblock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortLooksTest {
    private static final Path BLOCKSTATES = Path.of("src/main/resources/assets/arffornia/blockstates");

    @ParameterizedTest
    @ValueSource(strings = {"item_output_port", "fluid_input_port", "energy_input_port", "gas_input_port", "gas_output_port"})
    void theModelledFrontIsDrawnOnTheSideThePortFaces(String port) throws IOException {
        for (Direction front : Direction.values()) {
            assertEquals(front, drawnFront(port, "facing=" + front.getSerializedName()), port + " facing " + front);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"item_input_port", "fluid_output_port", "firebox"})
    void aPortThatMovesKeepsItsFrontWhileTheMachineWorks(String port) throws IOException {
        for (Direction front : Direction.values()) {
            for (boolean working : new boolean[]{false, true}) {
                assertEquals(front, drawnFront(port, "facing=" + front.getSerializedName() + ",working=" + working), port + " facing " + front);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Direction.class)
    void theGearOfTheKineticPortIsDrawnOnItsFront(Direction front) throws IOException {
        boolean reversed = front.getAxisDirection() == Direction.AxisDirection.NEGATIVE;

        assertEquals(front, drawnFront("kinetic_input_port", "axis=" + front.getAxis().getSerializedName() + ",reversed=" + reversed));
    }

    @ParameterizedTest
    @ValueSource(strings = {"item_input_port", "firebox"})
    void onlyTheWorkingLookIsAnimated(String port) throws IOException {
        assertFalse(isAnimated(modelOf(port, false)), port + " should stand still");
        assertTrue(isAnimated(modelOf(port, true)), port + " should move while the machine works");
    }

    /** Minecraft refuses a whole model for one box without a face, and draws the missing texture instead. */
    @Test
    void everyBoxOfAShippedModelHasAFace() throws IOException {
        List<Path> models;
        try (Stream<Path> files = Files.list(BLOCKSTATES.resolveSibling("models/block"))) {
            models = files.filter(file -> file.toString().endsWith(".json")).toList();
        }
        for (Path model : models) {
            JsonObject json = JsonParser.parseString(Files.readString(model)).getAsJsonObject();
            if (json.has("elements")) {
                json.getAsJsonArray("elements").forEach(box -> assertFalse(box.getAsJsonObject().getAsJsonObject("faces").isEmpty(), model + " has a box without a face: " + box));
            }
        }
    }

    /** The controller is hidden once its machine is formed: its window plays while it stands alone, or never. */
    @ParameterizedTest
    @ValueSource(strings = {"smelter_controller", "assembler_controller"})
    void theWindowOfAControllerPlaysAsSoonAsItIsPlaced(String controller) throws IOException {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            assertTrue(isAnimated(modelOf(controller, "facing=" + front.getSerializedName())), controller + " facing " + front);
            assertEquals(front, drawnFront(controller, "facing=" + front.getSerializedName()), controller + " facing " + front);
        }
    }

    private static String modelOf(String port, boolean working) throws IOException {
        return modelOf(port, "facing=north,working=" + working);
    }

    private static String modelOf(String block, String variant) throws IOException {
        return JsonParser.parseString(Files.readString(BLOCKSTATES.resolve(block + ".json"))).getAsJsonObject().getAsJsonObject("variants")
                .getAsJsonObject(variant).get("model").getAsString();
    }

    private static boolean isAnimated(String model) throws IOException {
        Path assets = BLOCKSTATES.getParent();
        JsonObject textures = JsonParser.parseString(Files.readString(assets.resolve("models/" + model.substring(model.indexOf(':') + 1) + ".json")))
                .getAsJsonObject().getAsJsonObject("textures");
        return textures.asMap().values().stream().map(texture -> texture.getAsString())
                .anyMatch(texture -> Files.exists(assets.resolve("textures/" + texture.substring(texture.indexOf(':') + 1) + ".png.mcmeta")));
    }

    private static Direction drawnFront(String block, String variant) throws IOException {
        JsonObject look = JsonParser.parseString(Files.readString(BLOCKSTATES.resolve(block + ".json")))
                .getAsJsonObject().getAsJsonObject("variants").getAsJsonObject(variant);
        Quaternionf turn = new Quaternionf().rotateYXZ((float) Math.toRadians(-degrees(look, "y")), (float) Math.toRadians(-degrees(look, "x")), 0);
        Vector3f front = turn.transform(new Vector3f(0, 0, -1));
        return Direction.getNearest(front.x, front.y, front.z);
    }

    private static int degrees(JsonObject look, String axis) {
        return look.has(axis) ? look.get(axis).getAsInt() : 0;
    }
}
