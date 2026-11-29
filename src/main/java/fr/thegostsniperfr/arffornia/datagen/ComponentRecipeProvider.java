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
import java.util.concurrent.CompletableFuture;

/**
 * Crafting-table recipes of the Arffornia components (spec 017 Noyau draft, stages 1 to 3). Their inputs come from
 * other pack mods, which do not exist when datagen runs, so the recipes are written as JSON with a
 * {@code neoforge:mod_loaded} condition per mod. Inputs from other mods are never unlocked by a milestone in the
 * generated progression (docs, {@code make progression-generate} with {@code --basics}): a basic that needs a gated
 * item makes every milestone delivering it depend on that milestone. A stage shows in the chain instead: each stage's
 * components consume the previous stage's.
 */
public final class ComponentRecipeProvider implements DataProvider {
    private static final JsonElement IRON_PLATE = anyOf(item("create:iron_sheet"), tag("c:plates/iron"));
    private static final JsonElement GLASS = tag("c:glass_blocks/colorless");
    private static final JsonElement REDSTONE = tag("c:dusts/redstone");

    private final PackOutput output;

    public ComponentRecipeProvider(PackOutput output) {
        this.output = output;
    }

    private record Recipe(String name, String result, List<String> mods, List<JsonElement> ingredients) {
    }

    private static List<Recipe> recipes() {
        List<Recipe> list = new ArrayList<>();
        list.add(recipe("drive_core", List.of("create"), times(2, item("create:andesite_alloy")), IRON_PLATE));
        list.add(recipe("osmium_lattice", List.of("mekanism", "create"), times(2, tag("c:ingots/osmium")), REDSTONE, IRON_PLATE));
        list.add(recipe("charged_lens", List.of("ae2"), item("ae2:certus_quartz_crystal"), REDSTONE, times(2, GLASS)));
        list.add(new Recipe("charged_lens_from_prosperity_shard", own("charged_lens"), List.of("mysticalagriculture"),
                flatten(item("mysticalagriculture:prosperity_shard"), REDSTONE, times(2, GLASS))));
        list.add(recipe("seed_core", List.of(), times(2, own("drive_core")), times(2, own("osmium_lattice")), own("charged_lens")));

        list.add(recipe("polymer_plate", List.of("industrialforegoing", "create"), times(2, item("industrialforegoing:plastic")), IRON_PLATE));
        list.add(recipe("energy_lattice", List.of("ae2", "oritech"), item("ae2:energy_cell"), item("oritech:basic_battery"),
                times(2, own("osmium_lattice"))));
        list.add(recipe("machine_core_pack", List.of("oritech"), item("oritech:machine_core_2"), item("oritech:motor"),
                times(2, own("drive_core"))));
        list.add(recipe("growth_matrix", List.of("mysticalagriculture", "industrialforegoing"),
                times(4, item("mysticalagriculture:inferium_essence")), times(2, item("industrialforegoing:fertilizer")),
                times(2, tag("c:crops")), own("charged_lens")));
        list.add(recipe("relay_core", List.of(), times(2, own("polymer_plate")), times(2, own("energy_lattice")),
                times(2, own("machine_core_pack")), own("growth_matrix")));

        list.add(recipe("pressure_frame", List.of("pneumaticcraft"), times(2, item("pneumaticcraft:ingot_iron_compressed")),
                times(2, own("polymer_plate")), tag("c:ingots/steel")));
        list.add(recipe("logic_module", List.of("ae2", "create"), item("ae2:silicon"), item("ae2:fluix_crystal"),
                anyOf(item("create:golden_sheet"), tag("c:plates/gold")), own("drive_core")));
        list.add(recipe("power_pack", List.of("oritech", "justdirethings"), times(2, own("energy_lattice")),
                item("oritech:advanced_battery"), item("justdirethings:ferricore_ingot")));
        list.add(recipe("mob_matrix", List.of("mysticalagriculture", "justdirethings"), times(2, tag("c:bones")),
                times(2, item("minecraft:rotten_flesh")), times(2, item("mysticalagriculture:inferium_essence")),
                item("justdirethings:ferricore_ingot")));
        list.add(recipe("control_frame", List.of(), own("pressure_frame"), own("logic_module")));
        list.add(recipe("living_core", List.of(), own("power_pack"), own("mob_matrix")));
        list.add(recipe("matrix_core", List.of(), own("control_frame"), own("living_core")));
        return list;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        var folder = output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve(Arffornia.MODID).resolve("recipe/component");
        return CompletableFuture.allOf(recipes().stream()
                .map(recipe -> DataProvider.saveStable(cache, json(recipe), folder.resolve(recipe.name() + ".json")))
                .toArray(CompletableFuture[]::new));
    }

    private static JsonObject json(Recipe recipe) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shapeless");
        json.addProperty("category", "misc");
        if (!recipe.mods().isEmpty()) {
            JsonArray conditions = new JsonArray();
            for (String mod : recipe.mods()) {
                JsonObject condition = new JsonObject();
                condition.addProperty("type", "neoforge:mod_loaded");
                condition.addProperty("modid", mod);
                conditions.add(condition);
            }
            json.add("neoforge:conditions", conditions);
        }
        JsonArray ingredients = new JsonArray();
        recipe.ingredients().forEach(ingredients::add);
        json.add("ingredients", ingredients);
        JsonObject result = new JsonObject();
        result.addProperty("id", recipe.result());
        result.addProperty("count", 1);
        json.add("result", result);
        return json;
    }

    private static Recipe recipe(String component, List<String> mods, Object... ingredients) {
        return new Recipe(component, own(component), mods, flatten(ingredients));
    }

    @SuppressWarnings("unchecked")
    private static List<JsonElement> flatten(Object... ingredients) {
        List<JsonElement> out = new ArrayList<>();
        for (Object ingredient : ingredients) {
            if (ingredient instanceof List<?> many) {
                out.addAll((List<JsonElement>) many);
            } else if (ingredient instanceof String component) {
                out.add(item(component));
            } else {
                out.add((JsonElement) ingredient);
            }
        }
        return out;
    }

    private static List<JsonElement> times(int count, Object ingredient) {
        JsonElement element = ingredient instanceof String component ? item(component) : (JsonElement) ingredient;
        List<JsonElement> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(element);
        }
        return out;
    }

    private static String own(String component) {
        return Arffornia.MODID + ":" + component;
    }

    private static JsonObject item(String id) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("item", id);
        return ingredient;
    }

    private static JsonObject tag(String id) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("tag", id);
        return ingredient;
    }

    private static JsonArray anyOf(JsonElement... alternatives) {
        JsonArray array = new JsonArray();
        for (JsonElement alternative : alternatives) {
            array.add(alternative);
        }
        return array;
    }

    @Override
    public String getName() {
        return "Arffornia component recipes";
    }
}
