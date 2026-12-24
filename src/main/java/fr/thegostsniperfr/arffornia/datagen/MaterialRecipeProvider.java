package fr.thegostsniperfr.arffornia.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * The Smelter and Alloy Furnace recipes of the first Arffornia materials (spec 028, "The items"), at
 * {@code data/arffornia/recipe/<machine>/<name>.json}. Every one costs 2,000 FE (10 FE a tick) over 200 ticks, the
 * vanilla furnace time; a firebox pays in fuel instead. A recipe with a {@code c:} tag input loads only while some mod
 * fills that tag. The coke crucible steel is an optional combo (docs#152): the base recipe stays.
 */
public final class MaterialRecipeProvider implements DataProvider {
    public static final int ENERGY = 2_000;
    public static final int TIME = 200;

    private final PackOutput output;

    public MaterialRecipeProvider(PackOutput output) {
        this.output = output;
    }

    private record Recipe(String path, JsonObject json) {
    }

    private static List<Recipe> recipes() {
        List<Recipe> list = new ArrayList<>();
        JsonObject woodTar = machine("smelter", List.of(sized(tag("minecraft:logs"), 4)), stack("minecraft:charcoal", 1));
        JsonArray tar = new JsonArray();
        JsonObject tarResult = new JsonObject();
        tarResult.addProperty("fluid", own("wood_tar"));
        tarResult.addProperty("amount", 250);
        tar.add(tarResult);
        woodTar.add("fluid_results", tar);
        list.add(new Recipe("smelter/wood_tar", woodTar));
        list.add(new Recipe("smelter/blister_steel", machine("smelter",
                List.of(sized(tag("c:ingots/iron"), 2), sized(item("minecraft:charcoal"), 1)), stack(own("blister_steel_ingot"), 2))));
        list.add(new Recipe("smelter/crucible_steel", machine("smelter",
                List.of(sized(item(own("blister_steel_ingot")), 2), sized(item("minecraft:clay_ball"), 1)), stack(own("crucible_steel_ingot"), 2))));
        list.add(new Recipe("smelter/crucible_steel_coke", withTags(machine("smelter",
                List.of(sized(item(own("blister_steel_ingot")), 2), sized(item("minecraft:clay_ball"), 1), sized(tag("c:coal_coke"), 1)),
                stack(own("crucible_steel_ingot"), 3)), "c:coal_coke")));
        list.add(new Recipe("smelter/galena_crystal", withTags(machine("smelter",
                List.of(sized(tag("c:ingots/lead"), 1), sized(item("minecraft:gunpowder"), 1)), stack(own("galena_crystal"), 1)),
                "c:ingots/lead")));
        list.add(new Recipe("alloy_furnace/gunmetal", withTags(machine("alloy_furnace",
                List.of(sized(tag("c:ingots/copper"), 6), sized(tag("c:ingots/tin"), 1), sized(tag("c:ingots/zinc"), 1)),
                stack(own("gunmetal_ingot"), 8)), "c:ingots/tin", "c:ingots/zinc")));
        list.addAll(assemblerRecipes());
        return list;
    }

    /** The item a guide page shows for a tag; a tag missing here stops the datagen, so no recipe is left out unseen. */
    private static final Map<String, String> TAG_EXAMPLES = Map.of("c:ingots/iron", "minecraft:iron_ingot", "c:ingots/copper", "minecraft:copper_ingot",
            "minecraft:logs", "minecraft:oak_log", "minecraft:planks", "minecraft:oak_planks", "c:crops", "minecraft:wheat");

    /** The recipes of {@code machine} that every world has, as a guide section; empty when it has none. */
    static String guideTable(String machine, GuideMarkdown.Language language) {
        List<String> rows = Stream.concat(recipes().stream().map(Recipe::json), ComponentRecipeProvider.assemblerRecipeJson())
                .filter(json -> json.get("machine").getAsString().equals(own(machine)) && !json.has("neoforge:conditions"))
                .map(MaterialRecipeProvider::guideRow).toList();
        return rows.isEmpty() ? "" : GuideMarkdown.recipeTable(language, rows);
    }

    /** The materials of ours that {@code machine} makes; the components of a stage have their own guide page. */
    static List<String> madeBy(String machine) {
        return recipes().stream().map(Recipe::json).filter(json -> json.get("machine").getAsString().equals(own(machine)))
                .flatMap(json -> Stream.concat(json.getAsJsonArray("results").asList().stream().map(result -> result.getAsJsonObject().get("id").getAsString()),
                        json.has("fluid_results") ? json.getAsJsonArray("fluid_results").asList().stream()
                                .map(result -> result.getAsJsonObject().get("fluid").getAsString() + "_bucket") : Stream.empty()))
                .filter(id -> id.startsWith(Arffornia.MODID + ":")).distinct().toList();
    }

    private static String guideRow(JsonObject recipe) {
        List<String> inputs = new ArrayList<>();
        for (JsonElement entry : recipe.getAsJsonArray("ingredients")) {
            JsonObject ingredient = entry.getAsJsonObject().getAsJsonObject("ingredient");
            String id = ingredient.has("item") ? ingredient.get("item").getAsString() : TAG_EXAMPLES.get(ingredient.get("tag").getAsString());
            inputs.add(entry.getAsJsonObject().get("count").getAsInt() + " " + GuideMarkdown.itemLink(Objects.requireNonNull(id, "no example item for " + ingredient)));
        }
        if (recipe.has("fluid_ingredients")) {
            recipe.getAsJsonArray("fluid_ingredients").forEach(fluid -> inputs.add(guideFluid(fluid.getAsJsonObject())));
        }
        JsonObject result = recipe.getAsJsonArray("results").get(0).getAsJsonObject();
        String made = result.get("count").getAsInt() + " " + GuideMarkdown.itemLink(result.get("id").getAsString());
        if (recipe.has("fluid_results")) {
            made += ", " + guideFluid(recipe.getAsJsonArray("fluid_results").get(0).getAsJsonObject());
        }
        return "| " + String.join(", ", inputs) + " | " + made + " |\n";
    }

    private static String guideFluid(JsonObject fluid) {
        return fluid.get("amount").getAsInt() + " mB " + GuideMarkdown.itemLink(fluid.get("fluid").getAsString() + "_bucket");
    }

    /** Spec 028: the seven parts and the two combos, made only by the Assembler. */
    private static List<Recipe> assemblerRecipes() {
        List<Recipe> list = new ArrayList<>();
        list.add(new Recipe("assembler/tarred_plank", withFluid(machine("assembler",
                List.of(sized(tag("minecraft:planks"), 4)), stack(own("tarred_plank"), 4)), 100)));
        list.add(new Recipe("assembler/bushed_hub", withMod(withFluid(machine("assembler",
                List.of(sized(item("create:shaft"), 1), sized(tag("c:ingots/copper"), 2)), stack(own("bushed_hub"), 1)), 50), "create")));
        list.add(new Recipe("assembler/steel_gear", withMod(machine("assembler",
                List.of(sized(item(own("blister_steel_ingot")), 3), sized(item("create:cogwheel"), 1)), stack(own("steel_gear"), 1)), "create")));
        list.add(new Recipe("assembler/waxed_wire", machine("assembler",
                List.of(sized(tag("c:ingots/copper"), 1), sized(item("minecraft:string"), 1), sized(item("minecraft:honeycomb"), 1)),
                stack(own("waxed_wire"), 4))));
        list.add(new Recipe("assembler/thermopile", machine("assembler",
                List.of(sized(item(own("waxed_wire")), 2), sized(tag("c:ingots/iron"), 1), sized(item(own("gunmetal_ingot")), 1)),
                stack(own("thermopile"), 1))));
        list.add(new Recipe("assembler/crusher_jaw", machine("assembler",
                List.of(sized(item(own("crucible_steel_ingot")), 2), sized(item(own("gunmetal_ingot")), 1)), stack(own("crusher_jaw"), 1))));
        list.add(new Recipe("assembler/crystal_detector", machine("assembler",
                List.of(sized(item(own("galena_crystal")), 1), sized(item(own("waxed_wire")), 1), sized(item(own("gunmetal_ingot")), 1)),
                stack(own("crystal_detector"), 1))));
        list.add(new Recipe("assembler/thermopile_constantan", withTags(machine("assembler",
                List.of(sized(item(own("waxed_wire")), 2), sized(tag("c:ingots/constantan"), 1), sized(item(own("gunmetal_ingot")), 1)),
                stack(own("thermopile"), 2)), "c:ingots/constantan")));
        list.add(new Recipe("assembler/crystal_detector_certus", withMod(machine("assembler",
                List.of(sized(item("ae2:charged_certus_quartz_crystal"), 1), sized(item(own("waxed_wire")), 1),
                        sized(item(own("gunmetal_ingot")), 1)), stack(own("crystal_detector"), 2)), "ae2")));
        return list;
    }

    private static JsonObject withFluid(JsonObject json, int woodTar) {
        JsonArray fluids = new JsonArray();
        JsonObject tar = new JsonObject();
        tar.addProperty("fluid", own("wood_tar"));
        tar.addProperty("amount", woodTar);
        fluids.add(tar);
        json.add("fluid_ingredients", fluids);
        return json;
    }

    /** Loads the recipe only with {@code mod}, whose item it names. */
    private static JsonObject withMod(JsonObject json, String mod) {
        JsonArray conditions = new JsonArray();
        JsonObject loaded = new JsonObject();
        loaded.addProperty("type", "neoforge:mod_loaded");
        loaded.addProperty("modid", mod);
        conditions.add(loaded);
        json.add("neoforge:conditions", conditions);
        return json;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        var folder = output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve(Arffornia.MODID).resolve("recipe");
        return CompletableFuture.allOf(recipes().stream()
                .map(recipe -> DataProvider.saveStable(cache, recipe.json(), folder.resolve(recipe.path() + ".json")))
                .toArray(CompletableFuture[]::new));
    }

    private static JsonObject machine(String machine, List<JsonObject> ingredients, JsonObject result) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "arffornia:machine");
        json.addProperty("machine", own(machine));
        JsonArray inputs = new JsonArray();
        ingredients.forEach(inputs::add);
        json.add("ingredients", inputs);
        JsonArray results = new JsonArray();
        results.add(result);
        json.add("results", results);
        json.addProperty("energy", ENERGY);
        json.addProperty("time", TIME);
        return json;
    }

    /** Loads the recipe only while every tag has an item: an empty tag would make a recipe nobody can run. */
    private static JsonObject withTags(JsonObject json, String... tags) {
        JsonArray conditions = new JsonArray();
        for (String tag : tags) {
            JsonObject empty = new JsonObject();
            empty.addProperty("type", "neoforge:tag_empty");
            empty.addProperty("tag", tag);
            JsonObject not = new JsonObject();
            not.addProperty("type", "neoforge:not");
            not.add("value", empty);
            conditions.add(not);
        }
        json.add("neoforge:conditions", conditions);
        return json;
    }

    private static JsonObject sized(JsonObject ingredient, int count) {
        JsonObject json = new JsonObject();
        json.add("ingredient", ingredient);
        json.addProperty("count", count);
        return json;
    }

    private static JsonObject item(String id) {
        JsonObject json = new JsonObject();
        json.addProperty("item", id);
        return json;
    }

    private static JsonObject tag(String id) {
        JsonObject json = new JsonObject();
        json.addProperty("tag", id);
        return json;
    }

    private static JsonObject stack(String id, int count) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("count", count);
        return json;
    }

    private static String own(String path) {
        return Arffornia.MODID + ":" + path;
    }

    @Override
    public String getName() {
        return "Arffornia material recipes";
    }
}
