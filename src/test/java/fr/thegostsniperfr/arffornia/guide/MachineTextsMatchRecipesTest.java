package fr.thegostsniperfr.arffornia.guide;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a machine's texts say goes in it must be what its recipes take. */
class MachineTextsMatchRecipesTest {
    private static final Path GENERATED = Path.of("src/generated/resources");
    private static final Path GUIDE = GENERATED.resolve("assets/arffornia/guides/arffornia/guide");
    private static final Path LANG = Path.of("src/main/resources/assets/arffornia/lang");
    private static final Pattern ORE_WORDS = Pattern.compile("(?iu)\\b(ores?|raw \\w+|minerais?)\\b");
    private static final Pattern ORE_IDS = Pattern.compile("(raw_|_ore\\b|:ores|raw_materials)");

    private static List<JsonObject> machineRecipes() throws IOException {
        try (Stream<Path> files = Files.walk(GENERATED.resolve("data/arffornia/recipe"))) {
            return files.filter(file -> file.toString().endsWith(".json")).map(MachineTextsMatchRecipesTest::json).filter(json -> json.has("machine")).toList();
        }
    }

    /** Every machine with a shipped recipe, so a new one is checked without being named here. */
    static List<String> machines() throws IOException {
        return machineRecipes().stream().map(recipe -> recipe.get("machine").getAsString().replace("arffornia:", "")).distinct().toList();
    }

    /** The machines whose texts may not name ore, since none of their recipes takes any. */
    static List<String> machinesWithoutOre() throws IOException {
        List<String> found = new ArrayList<>();
        for (String machine : machines()) {
            if (recipesOf(machine).stream().noneMatch(recipe -> ORE_IDS.matcher(recipe.get("ingredients").toString()).find())) {
                found.add(machine);
            }
        }
        return found;
    }

    private static List<JsonObject> recipesOf(String machine) throws IOException {
        return machineRecipes().stream().filter(json -> json.get("machine").getAsString().equals("arffornia:" + machine)).toList();
    }

    private static JsonObject json(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @ParameterizedTest
    @MethodSource("machinesWithoutOre")
    void noTextAsksForOreWhileNoRecipeTakesAny(String machine) throws IOException {
        List<String> wrong = new ArrayList<>();
        for (String language : List.of("en_us", "fr_fr")) {
            json(LANG.resolve(language + ".json")).entrySet().stream()
                    .filter(entry -> entry.getKey().matches("(gui\\.arffornia|arffornia\\.ponder)\\.(" + machine + "|machine)\\..*"))
                    .filter(entry -> ORE_WORDS.matcher(entry.getValue().getAsString()).find())
                    .forEach(entry -> wrong.add(language + " " + entry));
            Path page = GUIDE.resolve(language.equals("en_us") ? "" : "_fr_fr").resolve("multiblocks/" + machine + ".md");
            Files.readAllLines(page).stream().filter(line -> ORE_WORDS.matcher(line).find()).forEach(line -> wrong.add(page + ": " + line));
        }

        assertEquals(List.of(), wrong);
    }

    @ParameterizedTest
    @ValueSource(strings = {"smelter", "assembler"})
    void theGuidePageShowsTheIngredientsOfEveryRecipeAWorldAlwaysHas(String machine) throws IOException {
        for (String folder : List.of("", "_fr_fr")) {
            String page = Files.readString(GUIDE.resolve(folder).resolve("multiblocks/" + machine + ".md"));
            for (JsonObject recipe : recipesOf(machine)) {
                if (recipe.has("neoforge:conditions")) {
                    continue;
                }
                String result = recipe.getAsJsonArray("results").get(0).getAsJsonObject().get("id").getAsString();
                List<String> rows = page.lines().filter(line -> line.startsWith("|") && line.substring(line.lastIndexOf('|', line.length() - 2)).contains(result)).toList();

                assertEquals(1, rows.size(), "rows making " + result + " in " + folder + machine);
                for (JsonElement ingredient : recipe.getAsJsonArray("ingredients")) {
                    JsonObject wanted = ingredient.getAsJsonObject().getAsJsonObject("ingredient");
                    if (wanted.has("item")) {
                        assertTrue(rows.getFirst().contains(wanted.get("item").getAsString()), rows + " lacks " + wanted);
                    }
                }
            }
        }
    }
}
