package fr.thegostsniperfr.arffornia.multiblock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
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

    /** The belt once stood still for two seconds between two turns, so nobody saw it move. */
    @Test
    void theBeltOfTheItemInputPortNeverPausesAndEachStepIsADifferentDrawing() throws IOException {
        Path strip = BLOCKSTATES.resolveSibling("textures/block/item_in_a.png");
        JsonObject animation = JsonParser.parseString(Files.readString(strip.resolveSibling("item_in_a.png.mcmeta"))).getAsJsonObject().getAsJsonObject("animation");
        BufferedImage image = ImageIO.read(strip.toFile());
        int side = image.getWidth();

        List<List<Integer>> steps = animation.getAsJsonArray("frames").asList().stream().map(frame -> {
            assertTrue(frame.isJsonPrimitive(), "a step with a time of its own is a pause: " + frame);
            return IntStream.of(image.getRGB(0, frame.getAsInt() * side, side, side, null, 0, side)).boxed().toList();
        }).toList();

        assertEquals(steps.size(), Set.copyOf(steps).size(), "two steps of the belt look the same");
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
    @CsvSource({"smelter_controller, ',lit=true'", "assembler_controller, ''"})
    void theWindowOfAControllerPlaysAsSoonAsItIsPlaced(String controller, String placed) throws IOException {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            String variant = "facing=" + front.getSerializedName() + placed;
            assertTrue(isAnimated(modelOf(controller, variant)), controller + " " + variant);
            assertEquals(front, drawnFront(controller, variant), controller + " " + variant);
        }
    }

    @Test
    void theUnlitSmelterControllerStandsStillAndKeepsItsFront() throws IOException {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            String variant = "facing=" + front.getSerializedName() + ",lit=false";
            assertFalse(isAnimated(modelOf("smelter_controller", variant)), variant);
            assertEquals(front, drawnFront("smelter_controller", variant), variant);
        }
    }

    @Test
    void anEmptyFireboxShowsNoFire() throws IOException {
        Path textures = BLOCKSTATES.resolveSibling("textures/block");

        assertTrue(hasFire(textures.resolve("firebox_a.png")), "the burning firebox shows a fire");
        assertFalse(hasFire(textures.resolve("firebox_still.png")), "the empty firebox shows a fire");
    }

    private static boolean hasFire(Path texture) throws IOException {
        BufferedImage image = ImageIO.read(texture.toFile());
        return IntStream.range(0, image.getWidth() * image.getHeight()).map(i -> image.getRGB(i % image.getWidth(), i / image.getWidth()))
                .filter(argb -> argb >>> 24 != 0).anyMatch(argb -> (argb >> 16 & 0xFF) - (argb & 0xFF) > 60);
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
