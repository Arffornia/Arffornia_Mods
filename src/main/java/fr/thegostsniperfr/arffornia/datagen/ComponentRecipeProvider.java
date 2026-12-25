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
import java.util.stream.Stream;

/**
 * Crafting-table recipes of the Arffornia components (spec 017 Noyau draft, stages 1 to 3). Their inputs come from
 * other pack mods, which do not exist when datagen runs, so the recipes are written as JSON with a
 * {@code neoforge:mod_loaded} condition per mod. Inputs from other mods are never unlocked by a milestone in the
 * generated progression (docs, {@code make progression-generate} with {@code --basics}): a basic that needs a gated
 * item makes every milestone delivering it depend on that milestone. A stage shows in the chain instead: each stage's
 * components consume the previous stage's.
 * <p>
 * From stage 2 on, a flagship also takes one item that no milestone gates but that only a keystone machine of its stage
 * makes (spec 026 rule N7, owner decision 2026-12-09): crushed raw osmium from Create's crushing wheels for the Relay
 * Core, an osmium clump from Mekanism's purification chamber for the Matrix Core. Without it the flagship is craftable
 * from a fresh world, and the stage's Noyau module needs no keystone of that stage.
 * <p>
 * Each stage 1 basic part also has a machine route in a pack machine that costs about 20 % fewer pack items. The
 * machines' own recipe types are used, so JEI and the recipe dump list them with the machine. The Drive Core hand
 * recipe ends in {@code _manual_only}: Create's mixer also runs shapeless recipes, and a basin fed one item at a time
 * fills the cheaper-looking 3-item hand recipe before the 5-item mixing one, which would silently cancel the discount.
 * <p>
 * The stage 2 and 3 basics that no other component needs at the crafting table are Assembler recipes (spec 029 item
 * b5, owner go 2026-12-17 for the playable slice): their base recipe takes only vanilla, Arffornia and the tour mods'
 * items, and runs on the firebox. The shipped recipes that needed Oritech, Industrial Foregoing, PneumaticCraft or Just
 * Dire Things are now spec 029 alternatives in the same machine, loaded only with those mods.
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
        // The first goal needs plates before Create's press unlocks, and the small pack has no Engineer's Hammer.
        list.add(new Recipe("iron_sheet_manual_only", "create:iron_sheet", List.of("create"),
                flatten(times(2, tag("c:ingots/iron")), item(own("wrench")))));
        list.add(new Recipe("drive_core_manual_only", own("drive_core"), List.of("create"),
                flatten(times(2, item("create:andesite_alloy")), IRON_PLATE)));
        list.add(recipe("osmium_lattice", List.of("mekanism", "create"), times(2, tag("c:ingots/osmium")), REDSTONE, IRON_PLATE));
        list.add(recipe("charged_lens", List.of("ae2"), item("ae2:certus_quartz_crystal"), REDSTONE, times(2, GLASS)));
        list.add(new Recipe("charged_lens_from_prosperity_shard", own("charged_lens"), List.of("mysticalagriculture"),
                flatten(item("mysticalagriculture:prosperity_shard"), REDSTONE, times(2, GLASS))));
        list.add(recipe("seed_core", List.of(), times(2, own("drive_core")), times(2, own("osmium_lattice")), own("charged_lens")));

        list.add(recipe("relay_core", List.of("create"), times(2, own("polymer_plate")), times(2, own("energy_lattice")),
                times(2, own("machine_core_pack")), own("growth_matrix"), item("create:crushed_raw_osmium")));

        list.add(recipe("logic_module", List.of("ae2", "create"), item("ae2:silicon"), item("ae2:fluix_crystal"),
                anyOf(item("create:golden_sheet"), tag("c:plates/gold")), own("drive_core")));
        list.add(recipe("control_frame", List.of(), own("pressure_frame"), own("logic_module")));
        list.add(recipe("living_core", List.of(), own("power_pack"), own("mob_matrix")));
        list.add(recipe("matrix_core", List.of("mekanism"), own("control_frame"), own("living_core"),
                item("mekanism:clump_osmium")));
        return list;
    }

    private record MachineRecipe(String name, JsonObject json) {
    }

    static Stream<JsonObject> assemblerRecipeJson() {
        return assemblerRecipes().stream().map(MachineRecipe::json);
    }

    private static List<MachineRecipe> machineRecipes() {
        List<MachineRecipe> list = new ArrayList<>();
        list.add(new MachineRecipe("drive_core_from_mixing", createMixing(List.of("create"),
                flatten(times(3, item("create:andesite_alloy")), times(2, IRON_PLATE)), own("drive_core"), 2)));
        // Dust, not ingots: Mekanism's basic control circuit infuses osmium ingots with redstone too.
        list.add(new MachineRecipe("osmium_lattice_from_infusing", metallurgicInfusing(List.of("mekanism"),
                sized(tag("c:dusts/osmium"), 2), "mekanism:redstone", 10, own("osmium_lattice"), 1)));
        // The crystal in the middle: a shift-click puts it in the top slot as soon as one recipe asks for it there, where it never becomes dust.
        list.add(new MachineRecipe("charged_lens_from_inscriber", inscriberPress(List.of("ae2"),
                GLASS, item("ae2:certus_quartz_crystal"), REDSTONE, own("charged_lens"))));
        list.add(new MachineRecipe("charged_lens_from_inscriber_prosperity_shard", inscriberPress(List.of("ae2", "mysticalagriculture"),
                GLASS, item("mysticalagriculture:prosperity_shard"), REDSTONE, own("charged_lens"))));
        return list;
    }

    private static final JsonElement PAPER = item("minecraft:paper");
    private static final JsonElement CRUCIBLE_STEEL = item(own("crucible_steel_ingot"));
    private static final JsonElement INFERIUM = item("mysticalagriculture:inferium_essence");

    /** The basics' Assembler recipes, at {@code recipe/assembler/<name>.json}: each base, then its alternatives. */
    private static List<MachineRecipe> assemblerRecipes() {
        List<MachineRecipe> list = new ArrayList<>();
        list.add(assembler("iron_sheet", "forming", List.of("create"), List.of(), entries(2, tag("c:ingots/iron")),
                0, "create:iron_sheet", 1, 200));

        list.add(assembler("polymer_plate", "forming", List.of(), List.of(), entries(3, PAPER), 100, own("polymer_plate"), 1, 200));
        list.add(alternative(assembler("polymer_plate_plastic", "forming", List.of("industrialforegoing"), List.of(),
                entries(2, role(item("industrialforegoing:plastic"), "structure"), 1, role(tag("c:ingots/iron"), "structure"),
                        2, PAPER), 0, own("polymer_plate"), 2, 400), "polymer_plate", 1.48, "abundant_input"));

        list.add(assembler("energy_lattice", "joining", List.of(), List.of("c:ingots/zinc"),
                entries(2, item(own("osmium_lattice")), 4, tag("c:ingots/copper"), 2, tag("c:ingots/zinc"), 2, PAPER),
                0, own("energy_lattice"), 1, 200));
        list.add(alternative(assembler("energy_lattice_battery", "joining", List.of("ae2", "oritech"), List.of(),
                entries(1, role(item("ae2:energy_cell"), "energy"), 1, role(item("oritech:basic_battery"), "energy"),
                        3, item(own("osmium_lattice"))), 0, own("energy_lattice"), 2, 400),
                "energy_lattice", 1.84, "better_material"));

        list.add(assembler("machine_core_pack", "joining", List.of("create"), List.of(),
                entries(2, item(own("drive_core")), 1, item(own("steel_gear")), 4, item(own("waxed_wire")), 2, tag("c:ingots/iron")),
                0, own("machine_core_pack"), 1, 200));
        list.add(alternative(assembler("machine_core_pack_oritech", "joining", List.of("oritech", "create"), List.of(),
                entries(1, role(item("oritech:machine_core_2"), "motion"), 1, role(item("oritech:motor"), "motion"),
                        3, item(own("drive_core")), 4, item(own("waxed_wire"))), 0, own("machine_core_pack"), 1, 200),
                "machine_core_pack", 1.46, "skip_step"));

        list.add(assembler("growth_matrix", "joining", List.of(), List.of(),
                entries(6, item("minecraft:bone_meal"), 2, tag("c:crops"), 1, item(own("charged_lens"))),
                0, own("growth_matrix"), 1, 200));
        list.add(alternative(assembler("growth_matrix_fertilizer", "joining", List.of("mysticalagriculture", "industrialforegoing"), List.of(),
                entries(4, role(INFERIUM, "organic"), 2, role(item("industrialforegoing:fertilizer"), "organic"),
                        2, tag("c:crops"), 1, item(own("charged_lens"))), 0, own("growth_matrix"), 4, 800),
                "growth_matrix", 1.81, "better_material"));

        list.add(assembler("pressure_frame", "joining", List.of(), List.of(),
                entries(2, item(own("polymer_plate")), 3, CRUCIBLE_STEEL, 1, item(own("gunmetal_ingot"))),
                0, own("pressure_frame"), 1, 200));
        list.add(alternative(assembler("pressure_frame_compressed_iron", "joining", List.of("pneumaticcraft"), List.of("c:ingots/steel"),
                entries(2, role(item("pneumaticcraft:ingot_iron_compressed"), "structure"), 2, item(own("polymer_plate")),
                        1, role(tag("c:ingots/steel"), "structure")), 0, own("pressure_frame"), 1, 200),
                "pressure_frame", 1.72, "better_material"));

        list.add(assembler("power_pack", "joining", List.of("ae2"), List.of(),
                entries(2, item(own("energy_lattice")), 1, item("ae2:energy_cell"), 4, item(own("waxed_wire")), 2, CRUCIBLE_STEEL),
                0, own("power_pack"), 1, 200));
        list.add(alternative(assembler("power_pack_battery", "joining", List.of("oritech", "justdirethings"), List.of(),
                entries(2, item(own("energy_lattice")), 1, role(item("oritech:advanced_battery"), "energy"),
                        1, role(item("justdirethings:ferricore_ingot"), "structure")), 0, own("power_pack"), 1, 200),
                "power_pack", 1.92, "better_material"));

        list.add(assembler("mob_matrix", "joining", List.of("mysticalagriculture"), List.of(),
                entries(2, tag("c:bones"), 2, item("minecraft:rotten_flesh"), 2, INFERIUM, 1, CRUCIBLE_STEEL),
                0, own("mob_matrix"), 1, 200));
        list.add(alternative(assembler("mob_matrix_ferricore", "joining", List.of("mysticalagriculture", "justdirethings"), List.of(),
                entries(3, tag("c:bones"), 3, item("minecraft:rotten_flesh"), 3, role(INFERIUM, "organic"),
                        1, role(item("justdirethings:ferricore_ingot"), "structure")), 0, own("mob_matrix"), 2, 400),
                "mob_matrix", 1.31, "better_material"));
        return list;
    }

    /** An {@code arffornia:machine} recipe of the Assembler; {@code tags} must each be filled for it to load. */
    private static MachineRecipe assembler(String name, String process, List<String> mods, List<String> tags,
                                           List<JsonObject> ingredients, int woodTar, String result, int count, int time) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "arffornia:machine");
        addConditions(json, mods);
        if (!tags.isEmpty()) {
            JsonArray conditions = json.has("neoforge:conditions") ? json.getAsJsonArray("neoforge:conditions") : new JsonArray();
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
        }
        json.addProperty("machine", own("assembler"));
        json.addProperty("process", process);
        JsonArray inputs = new JsonArray();
        ingredients.forEach(inputs::add);
        json.add("ingredients", inputs);
        if (woodTar > 0) {
            JsonArray fluids = new JsonArray();
            JsonObject tar = new JsonObject();
            tar.addProperty("fluid", own("wood_tar"));
            tar.addProperty("amount", woodTar);
            fluids.add(tar);
            json.add("fluid_ingredients", fluids);
        }
        JsonArray results = new JsonArray();
        results.add(stack(result, count));
        json.add("results", results);
        json.addProperty("energy", MaterialRecipeProvider.ENERGY * time / MaterialRecipeProvider.TIME);
        json.addProperty("time", time);
        return new MachineRecipe("assembler/" + name, json);
    }

    /** Spec 029: marks {@code recipe} as an alternative of {@code assembler/<base>}, with its authored gain. */
    private static MachineRecipe alternative(MachineRecipe recipe, String base, double gain, String why) {
        JsonObject route = new JsonObject();
        route.addProperty("kind", "alternative");
        route.addProperty("base", own("assembler/" + base));
        route.addProperty("gain", gain);
        route.addProperty("why", why);
        recipe.json().add("route", route);
        return recipe;
    }

    /** Count and ingredient pairs, as sized machine ingredients. */
    private static List<JsonObject> entries(Object... countsAndIngredients) {
        List<JsonObject> out = new ArrayList<>();
        for (int i = 0; i < countsAndIngredients.length; i += 2) {
            JsonObject entry = new JsonObject();
            JsonElement ingredient = (JsonElement) countsAndIngredients[i + 1];
            if (ingredient instanceof JsonObject object && object.has(ROLE_KEY)) {
                entry.addProperty("role", object.get(ROLE_KEY).getAsString());
                ingredient = object.get("of");
            }
            entry.add("ingredient", ingredient);
            entry.addProperty("count", (int) countsAndIngredients[i]);
            out.add(entry);
        }
        return out;
    }

    /** Spec 029 role of a non-neutral input of an alternative; {@link #entries} moves it onto the sized entry. */
    private static JsonObject role(JsonElement ingredient, String role) {
        JsonObject tagged = new JsonObject();
        tagged.addProperty(ROLE_KEY, role);
        tagged.add("of", ingredient);
        return tagged;
    }

    private static final String ROLE_KEY = "arffornia:role";

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        var root = output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve(Arffornia.MODID).resolve("recipe");
        var folder = root.resolve("component");
        List<CompletableFuture<?>> writes = new ArrayList<>();
        assemblerRecipes().forEach(recipe -> writes.add(DataProvider.saveStable(cache, recipe.json(), root.resolve(recipe.name() + ".json"))));
        recipes().forEach(recipe -> writes.add(DataProvider.saveStable(cache, json(recipe), folder.resolve(recipe.name() + ".json"))));
        machineRecipes().forEach(recipe -> writes.add(DataProvider.saveStable(cache, recipe.json(), folder.resolve(recipe.name() + ".json"))));
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    private static JsonObject createMixing(List<String> mods, List<JsonElement> ingredients, String result, int count) {
        JsonObject json = typed("create:mixing", mods);
        JsonArray inputs = new JsonArray();
        ingredients.forEach(inputs::add);
        json.add("ingredients", inputs);
        JsonArray results = new JsonArray();
        results.add(stack(result, count));
        json.add("results", results);
        return json;
    }

    private static JsonObject metallurgicInfusing(List<String> mods, JsonObject itemInput, String chemicalTag, int amount,
                                                  String result, int count) {
        JsonObject json = typed("mekanism:metallurgic_infusing", mods);
        JsonObject chemical = new JsonObject();
        chemical.addProperty("amount", amount);
        chemical.addProperty("tag", chemicalTag);
        json.add("chemical_input", chemical);
        json.add("item_input", itemInput);
        json.add("output", stack(result, count));
        json.addProperty("per_tick_usage", false);
        return json;
    }

    private static JsonObject inscriberPress(List<String> mods, JsonElement top, JsonElement middle, JsonElement bottom, String result) {
        JsonObject json = typed("ae2:inscriber", mods);
        JsonObject slots = new JsonObject();
        slots.add("top", top);
        slots.add("middle", middle);
        slots.add("bottom", bottom);
        json.add("ingredients", slots);
        json.addProperty("mode", "press");
        json.add("result", stack(result, 1));
        return json;
    }

    private static JsonObject typed(String type, List<String> mods) {
        JsonObject json = new JsonObject();
        json.addProperty("type", type);
        addConditions(json, mods);
        return json;
    }

    private static void addConditions(JsonObject json, List<String> mods) {
        if (mods.isEmpty()) {
            return;
        }
        JsonArray conditions = new JsonArray();
        for (String mod : mods) {
            JsonObject condition = new JsonObject();
            condition.addProperty("type", "neoforge:mod_loaded");
            condition.addProperty("modid", mod);
            conditions.add(condition);
        }
        json.add("neoforge:conditions", conditions);
    }

    private static JsonObject stack(String id, int count) {
        JsonObject stack = new JsonObject();
        stack.addProperty("count", count);
        stack.addProperty("id", id);
        return stack;
    }

    private static JsonObject sized(JsonObject ingredient, int count) {
        JsonObject sized = ingredient.deepCopy();
        sized.addProperty("count", count);
        return sized;
    }

    private static JsonObject json(Recipe recipe) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shapeless");
        json.addProperty("category", "misc");
        addConditions(json, recipe.mods());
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
