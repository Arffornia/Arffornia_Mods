package fr.thegostsniperfr.arffornia.datagen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec 026 rule N7 (owner decision 2026-12-09): from stage 2 on, a flagship also takes one item that no milestone gates
 * but that only a keystone machine of its stage makes. Without it the flagship is craftable from a fresh world and the
 * stage's Noyau module needs no keystone of that stage.
 */
class FlagshipRecipeTest {
    private static final Path RECIPES = Path.of("src/generated/resources/data/arffornia/recipe/component");

    @ParameterizedTest(name = "{0} takes one {1}")
    @CsvSource({"relay_core, create:crushed_raw_osmium, create", "matrix_core, mekanism:clump_osmium, mekanism"})
    void flagshipTakesOneItemOnlyItsStageMachineMakes(String flagship, String extraInput, String mod) throws IOException {
        // Arrange
        JsonObject recipe = JsonParser.parseString(Files.readString(RECIPES.resolve(flagship + ".json"))).getAsJsonObject();

        // Act
        List<String> items = new ArrayList<>();
        for (JsonElement ingredient : recipe.getAsJsonArray("ingredients")) {
            items.add(ingredient.getAsJsonObject().get("item").getAsString());
        }

        // Assert
        assertEquals(1, items.stream().filter(extraInput::equals).count(), flagship + " ingredients: " + items);
        assertTrue(recipe.toString().contains("\"modid\":\"" + mod + "\""), flagship + " must be conditioned on " + mod);
    }
}
