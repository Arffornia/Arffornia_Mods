package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The tutorials the mod ships (spec 023 Testing, data): they load, every text is in both languages and fits its budget. */
class ShippedTutorialsTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final int OBJECTIVE_EN = 60;
    private static final int OBJECTIVE_FR = 72;
    private static final int HINT = 100;

    private static JsonObject file(String id) throws IOException {
        return JsonParser.parseString(Files.readString(RESOURCES.resolve("data/arffornia/arffornia_tutorial/" + id + ".json"))).getAsJsonObject();
    }

    private static Map<String, String> lang(String code) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/arffornia/lang/" + code + ".json"))).getAsJsonObject();
        Map<String, String> map = new java.util.HashMap<>();
        json.entrySet().forEach(e -> map.put(e.getKey(), e.getValue().getAsString()));
        return map;
    }

    private static final java.util.regex.Pattern ITEM = java.util.regex.Pattern.compile("%item:([a-z0-9_.-]+):([a-z0-9_./-]+)%");
    /** Width budgeted for an item of another mod, whose name is not in our lang files. */
    private static final String OTHER_ITEM = "x".repeat(16);

    /** What the player reads: a key placeholder renders as one short key name, an item as its name in that language. */
    private static int visibleLength(String text, Map<String, String> lang) {
        java.util.regex.Matcher matcher = ITEM.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String name = lang.getOrDefault("block." + matcher.group(1) + "." + matcher.group(2),
                    lang.getOrDefault("item." + matcher.group(1) + "." + matcher.group(2), OTHER_ITEM));
            matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(name));
        }
        matcher.appendTail(out);
        return out.toString().replaceAll("%(key|cap|mouse):[^%]+%", "[G]").length();
    }

    private static void keys(JsonElement element, String field, List<String[]> out) {
        if (element.isJsonObject()) {
            element.getAsJsonObject().entrySet().forEach(e -> keys(e.getValue(), e.getKey(), out));
        } else if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(e -> keys(e, field, out));
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() && element.getAsString().startsWith("tutorial.")) {
            out.add(new String[]{field, element.getAsString()});
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"new_player", "first_steps", "first_line", "first_line_home", "field_guide"})
    void theFileLoads(String id) throws Exception {
        TutorialDef def = TutorialParser.parse(ResourceLocation.fromNamespaceAndPath("arffornia", id), file(id));

        assertEquals("arffornia:" + id, def.key());
    }

    @ParameterizedTest
    @ValueSource(strings = {"new_player", "first_steps", "first_line", "first_line_home", "field_guide"})
    void everyTextIsInBothLanguagesWithinItsBudget(String id) throws IOException {
        Map<String, String> en = lang("en_us");
        Map<String, String> fr = lang("fr_fr");
        List<String[]> texts = new ArrayList<>();
        keys(file(id), "", texts);

        for (String[] text : texts) {
            String key = text[1];
            assertTrue(en.containsKey(key) && fr.containsKey(key), key + " is missing in a language");
            if (text[0].equals("objective") && !key.endsWith(".text")) {
                assertTrue(visibleLength(en.get(key), en) <= OBJECTIVE_EN, key + " is too long in English");
                assertTrue(visibleLength(fr.get(key), fr) <= OBJECTIVE_FR, key + " is too long in French");
            } else if (text[0].equals("hint") || text[0].equals("text") || key.endsWith(".text")) {
                assertTrue(visibleLength(en.get(key), en) <= HINT && visibleLength(fr.get(key), fr) <= HINT, key + " is too long");
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void theFirstGoalHintSaysHowToMakeAnIronPlateWithoutThePress(String code) throws IOException {
        Map<String, String> lang = lang(code);

        for (String key : List.of("hint", "open")) {
            String told = lang.get("tutorial.arffornia.first_steps.deliver_goal." + key);
            assertTrue(told.contains("%item:arffornia:wrench%"), told);
        }
    }

    @Test
    void theFrenchTextsUseOneNameForAStageAndOneForTheElevator() throws IOException {
        List<String> old = lang("fr_fr").entrySet().stream().filter(text -> text.getValue().toLowerCase(java.util.Locale.ROOT).matches("(?s).*(palier|orbital).*"))
                .map(Map.Entry::getKey).toList();

        assertEquals(List.of(), old);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void theFirstStepSaysWhereItsItemsAndItsCraftingTableComeFrom(String code) throws IOException {
        Map<String, String> texts = lang(code);
        String table = code.equals("fr_fr") ? "établi" : "crafting table";
        String planks = code.equals("fr_fr") ? "planches" : "planks";

        assertTrue(texts.get("tutorial.arffornia.first_steps.craft_elevator.objective").contains(table));
        assertTrue(texts.get("tutorial.arffornia.first_steps.craft_elevator.hint").contains(planks));
    }

    /** The player searches the page for a name, not for something that glows. */
    @ParameterizedTest
    @ValueSource(strings = {"new_player.pick_goal.objective", "new_player.pick_goal.hint", "first_steps.target_goal.objective", "first_steps.target_goal.hint"})
    void aStepThatAsksToTargetAGoalNamesIt(String text) throws IOException {
        JsonObject title = JsonParser.parseString(Files.readString(RESOURCES.resolve("data/arffornia/arffornia_tutorial_milestone/tutorial/first_power.json")))
                .getAsJsonObject().getAsJsonObject("title");

        assertTrue(lang("en_us").get("tutorial.arffornia." + text).contains(title.get("en").getAsString()));
        assertTrue(lang("fr_fr").get("tutorial.arffornia." + text).contains(title.get("fr").getAsString()));
    }

    /** What the tour hands out for the Smelter is what a real Smelter recipe takes, and no text promises to melt ore. */
    @Test
    void theSmelterStepGivesAndNamesWhatItsRecipeTakes() throws IOException {
        JsonObject recipe = JsonParser.parseString(Files.readString(Path.of("src/generated/resources/data/arffornia/recipe/smelter/crucible_steel.json"))).getAsJsonObject();
        JsonObject step = file("new_player").getAsJsonArray("steps").asList().stream().map(JsonElement::getAsJsonObject)
                .filter(s -> s.get("id").getAsString().equals("use_smelter")).findFirst().orElseThrow();
        Map<String, Integer> given = new java.util.HashMap<>();
        step.getAsJsonArray("on_enter").asList().stream().map(JsonElement::getAsJsonObject).filter(a -> a.get("type").getAsString().equals("stock"))
                .forEach(a -> given.put(a.get("item").getAsString(), a.has("count") ? a.get("count").getAsInt() : 1));

        recipe.getAsJsonArray("ingredients").forEach(needed -> {
            String item = needed.getAsJsonObject().getAsJsonObject("ingredient").get("item").getAsString();
            assertEquals(needed.getAsJsonObject().get("count").getAsInt(), given.get(item), item);
        });
        lang("en_us").forEach((key, text) -> {
            if (key.startsWith("tutorial.arffornia.new_player.")) {
                assertTrue(!text.matches("(?i).*\\bores?\\b.*"), key + ": " + text);
            }
        });
    }

    /** The post's tab counts what is built; a second count of the step under way read as another number for the same site. */
    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void noTextCountsTheStepsOfTheSiteAsPhases(String code) throws IOException {
        List<String> counted = lang(code).entrySet().stream().filter(text -> text.getValue().matches("(?i).*phase %.*")).map(Map.Entry::getKey).toList();

        assertEquals(List.of(), counted);
    }

    /** One press must end them all for a player who knows modpacks. */
    @Test
    void everyTipOnTheBasicsCanSwitchItsWholeCategoryOff() throws IOException {
        List<JsonObject> basics = file("field_guide").getAsJsonArray("steps").asList().stream().map(JsonElement::getAsJsonObject)
                .filter(tip -> tip.get("category").getAsString().equals("basics")).toList();

        assertTrue(!basics.isEmpty());
        for (JsonObject tip : basics) {
            JsonObject toast = tip.getAsJsonArray("on_complete").get(0).getAsJsonObject();
            assertEquals("basics", toast.has("known") ? toast.get("known").getAsString() : "none", tip.get("id").getAsString());
        }
    }

    private static JsonObject recipe(String path) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/generated/resources/data/arffornia/recipe/" + path + ".json"))).getAsJsonObject();
    }

    private static int given(String tutorial, String stepId, String item) throws IOException {
        return file(tutorial).getAsJsonArray("steps").asList().stream().map(JsonElement::getAsJsonObject).filter(step -> step.get("id").getAsString().equals(stepId))
                .flatMap(step -> step.getAsJsonArray("on_enter").asList().stream()).map(JsonElement::getAsJsonObject)
                .filter(action -> action.get("type").getAsString().equals("stock") && action.get("item").getAsString().equals(item))
                .mapToInt(action -> action.has("count") ? action.get("count").getAsInt() : 1).sum();
    }

    /** The lesson asks for all its logs, then for a full bucket: true only while the recipe gives that much tar. */
    @Test
    void theLogsTheFirstLineAsksForFillExactlyItsBucket() throws IOException {
        JsonObject tar = recipe("smelter/wood_tar");
        int logsPerBatch = tar.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("count").getAsInt();
        int tarPerBatch = tar.getAsJsonArray("fluid_results").get(0).getAsJsonObject().get("amount").getAsInt();
        int logs = given("first_line", "cook_tar", "minecraft:oak_log");

        assertEquals(1000, logs / logsPerBatch * tarPerBatch);
        for (String language : List.of("en_us", "fr_fr")) {
            assertTrue(lang(language).get("tutorial.arffornia.first_line.cook_tar.hint").contains(logs + " %item:minecraft:oak_log%"), language);
        }
    }

    @Test
    void thePlanksOfTheFirstLineAreEnoughForAPartWithABatchToSpare() throws IOException {
        int planks = recipe("assembler/tarred_plank").getAsJsonArray("ingredients").get(0).getAsJsonObject().get("count").getAsInt();

        assertEquals(2 * planks, given("first_line", "first_part", "minecraft:oak_planks"));
    }
}
