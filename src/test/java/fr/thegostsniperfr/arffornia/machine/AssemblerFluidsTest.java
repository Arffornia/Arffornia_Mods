package fr.thegostsniperfr.arffornia.machine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AssemblerFluidsTest {
    private static final Path RECIPES = Path.of("src/generated/resources/data/arffornia/recipe/assembler");

    /** The Assembler's empty tank tells how to get wood tar: a recipe with another fluid needs its own sentence. */
    @Test
    void everyFluidTheAssemblerTakesIsWoodTar() throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(RECIPES)) {
            files = list.filter(file -> file.toString().endsWith(".json")).toList();
        }

        assertFalse(files.isEmpty());
        for (Path file : files) {
            JsonObject recipe = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (recipe.has("fluid_ingredients")) {
                for (JsonElement fluid : recipe.getAsJsonArray("fluid_ingredients")) {
                    assertEquals("arffornia:wood_tar", fluid.getAsJsonObject().get("fluid").getAsString(), file.toString());
                }
            }
        }
    }
}
