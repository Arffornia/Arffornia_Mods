package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * What a shipped tutorial names must exist where the player meets it: milestone keys in the website's published model
 * ({@code model-snapshot.json}, refreshed by {@code tools/progression/refresh-model-snapshot.sh}), key mappings in the
 * pack's bindings ({@code keys/pack-keys.txt}), items in this mod, in vanilla or in the pack ({@code pack-items.txt}).
 * A key that exists only in the tutorial makes a step nobody can finish.
 */
class TutorialLintTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path GENERATED = Path.of("src/generated/resources");
    private static final Path TEST_RESOURCES = Path.of("src/test/resources");
    private static final Path TUTORIALS = RESOURCES.resolve("data/arffornia/arffornia_tutorial");
    private static final Path SANDBOX_MILESTONES = RESOURCES.resolve("data/arffornia/" + SandboxMilestones.DIRECTORY);
    private static final Pattern KEY = Pattern.compile("%key:([A-Za-z0-9_.:/-]+)%");
    private static final Pattern ITEM = Pattern.compile("%item:([A-Za-z0-9_.:/-]+)%");
    private static final Set<String> ITEM_FIELDS = Set.of("item", "icon", "block");
    private static final Set<String> MILESTONE_FIELDS = Set.of("milestone", "viewer_card");

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static List<Path> files(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static void strings(JsonElement element, String field, BiConsumer<String, String> out) {
        if (element.isJsonObject()) {
            element.getAsJsonObject().entrySet().forEach(e -> strings(e.getValue(), e.getKey(), out));
        } else if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(e -> strings(e, field, out));
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            out.accept(field, element.getAsString());
        }
    }

    private static Set<String> modelKeys() throws IOException {
        Set<String> keys = new HashSet<>();
        read(TEST_RESOURCES.resolve("progression/model-snapshot.json")).getAsJsonArray("milestones")
                .forEach(m -> keys.add(m.getAsJsonObject().get("key").getAsString()));
        return keys;
    }

    private static Set<String> lines(Path path) throws IOException {
        Set<String> out = new HashSet<>();
        for (String line : Files.readAllLines(path)) {
            String trimmed = line.strip();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                out.add(trimmed.split(" ")[0]);
            }
        }
        return out;
    }

    private static Map<String, String> lang(String code) throws IOException {
        Map<String, String> map = new java.util.HashMap<>();
        read(RESOURCES.resolve("assets/arffornia/lang/" + code + ".json")).entrySet().forEach(e -> map.put(e.getKey(), e.getValue().getAsString()));
        return map;
    }

    private static boolean itemExists(String id, Set<String> packItems) {
        int colon = id.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : id.substring(0, colon);
        String path = id.substring(colon + 1);
        String model = "assets/" + namespace + "/models/item/" + path + ".json";
        return switch (namespace) {
            case "arffornia" -> Files.exists(RESOURCES.resolve(model)) || Files.exists(GENERATED.resolve(model));
            case "minecraft" -> TutorialLintTest.class.getClassLoader().getResource(model) != null;
            default -> packItems.contains(id);
        };
    }

    @Test
    void everyMilestoneATutorialNamesIsInTheWebsiteModel() throws IOException {
        Set<String> model = modelKeys();
        Set<String> missing = new TreeSet<>();

        for (Path file : files(TUTORIALS)) {
            strings(read(file), "", (field, value) -> {
                if (MILESTONE_FIELDS.contains(field) && !model.contains(value)) {
                    missing.add(file.getFileName() + ": " + field + " " + value);
                }
            });
        }
        for (Path file : files(SANDBOX_MILESTONES)) {
            String key = SANDBOX_MILESTONES.relativize(file).toString().replace('\\', '/').replaceAll("\\.json$", "");
            if (!model.contains(key)) {
                missing.add(SandboxMilestones.DIRECTORY + "/" + key + ".json: no milestone " + key);
            }
        }

        assertEquals(Set.of(), missing, "not in the website model (refresh it with tools/progression/refresh-model-snapshot.sh)");
    }

    @Test
    void everyKeyATextNamesIsAKeyOfThePack() throws IOException {
        Set<String> bindings = lines(TEST_RESOURCES.resolve("keys/pack-keys.txt"));
        Set<String> missing = new TreeSet<>();

        for (String code : List.of("en_us", "fr_fr")) {
            lang(code).forEach((key, text) -> {
                Matcher matcher = KEY.matcher(text);
                while (matcher.find()) {
                    if (!bindings.contains(matcher.group(1))) {
                        missing.add(code + " " + key + ": " + matcher.group(1));
                    }
                }
            });
        }

        assertEquals(Set.of(), missing, "no such key mapping in keys/pack-keys.txt");
    }

    @Test
    void everyItemATutorialNamesExists() throws IOException {
        assertNotNull(getClass().getClassLoader().getResource("assets/minecraft/models/item/diamond.json"), "vanilla assets on the test classpath");
        Set<String> packItems = lines(TEST_RESOURCES.resolve("progression/pack-items.txt"));
        List<String[]> named = new ArrayList<>();
        for (Path file : files(TUTORIALS)) {
            strings(read(file), "", (field, value) -> {
                if (ITEM_FIELDS.contains(field) && !value.startsWith("#")) {
                    named.add(new String[]{file.getFileName().toString(), value});
                } else if ("progress".equals(field) && value.startsWith("recipe:")) {
                    named.add(new String[]{file.getFileName().toString(), value.substring("recipe:".length())});
                }
            });
        }
        for (Path file : files(SANDBOX_MILESTONES)) {
            strings(read(file), "", (field, value) -> {
                if ("item".equals(field)) {
                    named.add(new String[]{file.getFileName().toString(), value});
                }
            });
        }
        for (String code : List.of("en_us", "fr_fr")) {
            for (String text : lang(code).values()) {
                Matcher matcher = ITEM.matcher(text);
                while (matcher.find()) {
                    named.add(new String[]{code, matcher.group(1)});
                }
            }
        }
        Set<String> missing = new TreeSet<>();

        for (String[] item : named) {
            if (!itemExists(item[1], packItems)) {
                missing.add(item[0] + ": " + item[1]);
            }
        }

        assertEquals(Set.of(), missing, "no such item in this mod, vanilla or progression/pack-items.txt");
    }
}
