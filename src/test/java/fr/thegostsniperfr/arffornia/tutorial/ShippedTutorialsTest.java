package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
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

    /** What the player reads: a key placeholder renders as one short key name. */
    private static int visibleLength(String text) {
        return text.replaceAll("%key:[^%]+%", "[G]").length();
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
    @ValueSource(strings = {"new_player", "first_steps", "field_guide"})
    void theFileLoads(String id) throws Exception {
        TutorialDef def = TutorialParser.parse(ResourceLocation.fromNamespaceAndPath("arffornia", id), file(id));

        assertEquals("arffornia:" + id, def.key());
    }

    @ParameterizedTest
    @ValueSource(strings = {"new_player", "first_steps", "field_guide"})
    void everyTextIsInBothLanguagesWithinItsBudget(String id) throws IOException {
        Map<String, String> en = lang("en_us");
        Map<String, String> fr = lang("fr_fr");
        List<String[]> texts = new ArrayList<>();
        keys(file(id), "", texts);

        for (String[] text : texts) {
            String key = text[1];
            assertTrue(en.containsKey(key) && fr.containsKey(key), key + " is missing in a language");
            if (text[0].equals("objective") && !key.endsWith(".text")) {
                assertTrue(visibleLength(en.get(key)) <= OBJECTIVE_EN, key + " is too long in English");
                assertTrue(visibleLength(fr.get(key)) <= OBJECTIVE_FR, key + " is too long in French");
            } else if (text[0].equals("hint") || key.endsWith(".text")) {
                assertTrue(visibleLength(en.get(key)) <= HINT && visibleLength(fr.get(key)) <= HINT, key + " is too long");
            }
        }
    }
}
