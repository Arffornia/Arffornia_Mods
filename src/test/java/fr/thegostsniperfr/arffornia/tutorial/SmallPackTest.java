package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The private beta runs a small pack: 37 mods of the full pack's 330. A newcomer there must be able to get whatever the
 * tutorials, the texts and the first goals ask for. The pack's items and goals are copies, refreshed by
 * {@code tools/progression/refresh-small-pack.sh}.
 */
class SmallPackTest {
    private static final Path MAIN = Path.of("src/main/resources");
    private static final Path GENERATED = Path.of("src/generated/resources");
    private static final Path PROGRESSION = Path.of("src/test/resources/progression");
    private static final Pattern NAMED_ITEM = Pattern.compile("%item:([a-z0-9_.-]+:[a-z0-9_./-]+)%");
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Set<String> ITEM_FIELDS = Set.of("item", "icon", "block");
    private static final int LAST_STAGE_CHECKED = 2;
    private static final String FIRST_GOAL = "tutorial/first_power";
    /** In the registry, but only Create's press or a recipe of ours makes it: no ore or plain craft gives one. */
    private static final String IRON_SHEET = "create:iron_sheet";
    private static final String PRESS = "create:mechanical_press";

    private record Goal(String key, int stage, Set<String> requires, Set<String> deliver, Set<String> unlocks) {
    }

    private record Recipe(String gate, boolean byHand, List<Set<String>> inputs, Set<String> results) {
    }

    private static final Set<String> items = new HashSet<>();
    private static final Set<String> tags = new HashSet<>();
    private static final Set<String> mods = new HashSet<>();
    private static final Map<String, Goal> goals = new HashMap<>();
    private static final List<Recipe> recipes = new ArrayList<>();

    @BeforeAll
    static void readThePack() throws IOException {
        try (var in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(PROGRESSION.resolve("small-pack.registry.json.gz"))), StandardCharsets.UTF_8)) {
            JsonObject registry = JsonParser.parseReader(in).getAsJsonObject();
            items.addAll(strings(registry.get("items")));
            tags.addAll(strings(registry.get("itemTags")));
            mods.addAll(strings(registry.get("mods")));
        }
        for (JsonElement element : read(PROGRESSION.resolve("small-pack-goals.json")).getAsJsonArray("goals")) {
            JsonObject goal = element.getAsJsonObject();
            String key = goal.get("key").getAsString();
            goals.put(key, new Goal(key, goal.get("stage").getAsInt(), strings(goal.get("requires")), goal.getAsJsonObject("deliver").keySet(),
                    strings(goal.get("unlocks"))));
        }
        for (Path root : List.of(MAIN.resolve("data"), GENERATED.resolve("data"))) {
            for (Path file : json(root)) {
                if (file.toString().replace('\\', '/').contains("/recipe/")) {
                    JsonObject recipe = read(file);
                    if (!recipe.has("neoforge:conditions") || recipe.getAsJsonArray("neoforge:conditions").asList().stream().allMatch(c -> holds(c.getAsJsonObject()))) {
                        parse(recipe);
                    }
                }
            }
        }
    }

    @Test
    void everyItemATutorialAsksForIsInTheSmallPack() throws IOException {
        Set<String> missing = new TreeSet<>();

        for (String directory : List.of("arffornia_tutorial", SandboxMilestones.DIRECTORY)) {
            for (Path file : json(MAIN.resolve("data/arffornia/" + directory))) {
                named(read(file), "", missing, file.getFileName().toString());
            }
        }

        assertEquals(Set.of(), missing, "a tutorial names an item the small pack does not have");
    }

    /** Covers the next-step hints, the machine sheets and the tips too: they all name items this way. */
    @Test
    void everyItemATextNamesIsInTheSmallPack() throws IOException {
        Set<String> missing = new TreeSet<>();

        for (String code : List.of("en_us", "fr_fr")) {
            read(MAIN.resolve("assets/arffornia/lang/" + code + ".json")).entrySet().forEach(text -> {
                Matcher matcher = NAMED_ITEM.matcher(text.getValue().getAsString());
                while (matcher.find()) {
                    if (!exists(matcher.group(1))) {
                        missing.add(code + " " + text.getKey() + ": " + matcher.group(1));
                    }
                }
            });
        }

        assertEquals(Set.of(), missing, "a text names an item the small pack does not have");
    }

    @Test
    void everyGoalOfTheFirstTwoStagesCanBeDeliveredWithWhatTheGoalsBeforeItUnlock() {
        Set<String> stuck = new TreeSet<>();

        goals.values().stream().filter(goal -> goal.stage() <= LAST_STAGE_CHECKED).forEach(goal -> {
            Set<String> have = obtainable(goal, false);
            goal.deliver().stream().filter(item -> !isObtainable(item, have, goal)).forEach(item -> stuck.add(goal.key() + ": " + item));
        });

        assertEquals(Set.of(), stuck, "a goal asks for an item its player cannot make yet");
    }

    /** The lesson on our machines comes after the first goal. */
    @Test
    void theFirstGoalNeedsNoMachine() {
        Goal first = goals.get(FIRST_GOAL);

        Set<String> have = obtainable(first, true);

        assertEquals(List.of(), first.deliver().stream().filter(item -> !isObtainable(item, have, first)).toList(), "not craftable by hand");
    }

    /** What our recipes make for a player who delivered every goal {@code goal} requires, from the pack's other items. */
    private static Set<String> obtainable(Goal goal, boolean byHandOnly) {
        Set<String> delivered = before(goal);
        Set<String> have = new HashSet<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Recipe recipe : recipes) {
                boolean open = recipe.gate().isEmpty() || delivered.contains(recipe.gate());
                if (open && (recipe.byHand() || !byHandOnly)
                        && recipe.inputs().stream().allMatch(options -> options.stream().anyMatch(option -> isObtainable(option, have, goal)))) {
                    grew |= have.addAll(recipe.results());
                }
            }
        }
        return have;
    }

    private static boolean isObtainable(String id, Set<String> made, Goal goal) {
        if (made.contains(id)) {
            return true;
        }
        if (id.equals("#c:plates/iron")) {
            return isObtainable(IRON_SHEET, made, goal);
        }
        if (id.startsWith("#")) {
            return tags.contains(id.substring(1));
        }
        if (id.startsWith("arffornia:")) {
            return false;
        }
        return items.contains(id) && !isLocked(id, goal) && (!id.equals(IRON_SHEET) || !isLocked(PRESS, goal));
    }

    private static boolean isLocked(String item, Goal goal) {
        Set<String> delivered = before(goal);
        List<Goal> unlocking = goals.values().stream().filter(other -> other.unlocks().contains(item)).toList();
        return !unlocking.isEmpty() && unlocking.stream().noneMatch(other -> delivered.contains(other.key()));
    }

    private static Set<String> before(Goal goal) {
        Set<String> delivered = new HashSet<>();
        for (String key : goal.requires()) {
            if (delivered.add(key)) {
                delivered.addAll(before(goals.get(key)));
            }
        }
        return delivered;
    }

    private static void parse(JsonObject json) {
        boolean staged = json.get("type").getAsString().equals("arffornia:staged");
        JsonObject recipe = staged ? json.getAsJsonObject("recipe") : json;
        String type = recipe.get("type").getAsString();
        boolean byHand = type.startsWith("minecraft:crafting_");
        if (!byHand && !type.equals("arffornia:machine")) {
            return;
        }
        List<Set<String>> inputs = new ArrayList<>();
        if (recipe.has("key")) {
            recipe.getAsJsonObject("key").entrySet().forEach(entry -> inputs.add(options(entry.getValue())));
        }
        if (recipe.has("ingredients")) {
            recipe.getAsJsonArray("ingredients").forEach(ingredient -> inputs.add(options(ingredient)));
        }
        Set<String> results = new HashSet<>();
        if (recipe.has("result")) {
            results.add(recipe.getAsJsonObject("result").get("id").getAsString());
        }
        if (recipe.has("results")) {
            recipe.getAsJsonArray("results").forEach(result -> results.add(result.getAsJsonObject().get("id").getAsString()));
        }
        String gate = staged ? json.get("gate").getAsString().substring("arffornia:milestone/".length()) : "";
        recipes.add(new Recipe(gate, byHand, inputs, results));
    }

    private static Set<String> options(JsonElement ingredient) {
        Set<String> out = new HashSet<>();
        if (ingredient.isJsonArray()) {
            ingredient.getAsJsonArray().forEach(option -> out.addAll(options(option)));
            return out;
        }
        JsonObject object = ingredient.getAsJsonObject();
        if (object.has("ingredient")) {
            return options(object.get("ingredient"));
        }
        out.add(object.has("item") ? object.get("item").getAsString() : "#" + object.get("tag").getAsString());
        return out;
    }

    private static boolean holds(JsonObject condition) {
        return switch (condition.get("type").getAsString()) {
            case "neoforge:mod_loaded" -> mods.contains(condition.get("modid").getAsString());
            case "neoforge:tag_empty" -> !tags.contains(condition.get("tag").getAsString());
            case "neoforge:not" -> !holds(condition.getAsJsonObject("value"));
            default -> throw new IllegalStateException("unknown recipe condition " + condition);
        };
    }

    private static void named(JsonElement element, String field, Set<String> missing, String file) {
        if (element.isJsonObject()) {
            element.getAsJsonObject().entrySet().forEach(entry -> named(entry.getValue(), entry.getKey(), missing, file));
        } else if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(child -> named(child, field, missing, file));
        } else if (ITEM_FIELDS.contains(field) && ID.matcher(element.getAsString()).matches() && !exists(element.getAsString())) {
            missing.add(file + ": " + element.getAsString());
        }
    }

    /** Ours are left to {@link TutorialLintTest}: the pack's list is as old as the mod version it was made from. */
    private static boolean exists(String id) {
        return id.startsWith("arffornia:") || items.contains(id) || id.startsWith("minecraft:");
    }

    private static Set<String> strings(JsonElement array) {
        Set<String> out = new HashSet<>();
        array.getAsJsonArray().forEach(value -> out.add(value.getAsString()));
        return out;
    }

    private static List<Path> json(Path directory) throws IOException {
        try (Stream<Path> walk = Files.walk(directory)) {
            return walk.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
}
