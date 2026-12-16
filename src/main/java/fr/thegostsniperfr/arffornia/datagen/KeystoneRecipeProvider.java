package fr.thegostsniperfr.arffornia.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.Stages;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Stage 1 keystone recipes (spec 028 "Keystone replacements, stage 1"): each one is written at the original's id, so it
 * replaces every copy of the original, and wrapped in the {@code arffornia:staged} lock of its stage 1 milestone, so the
 * lock holds without the website pack (the tutorial runs without it). The website pack, loaded last, writes the same
 * ids from the generated progression and wins. Six take an Arffornia part made in the Assembler; the hand crank keeps
 * Create's recipe and is the tutorial's unlock. Shapes and keys are the originals' with only the part changed.
 */
public final class KeystoneRecipeProvider implements DataProvider {
    private record Milestone(String key, String en, String fr) {
    }

    private record Keystone(String id, List<String> mods, Milestone milestone, String result, String[] pattern,
                            Map<Character, JsonObject> key) {
    }

    private static final Milestone FIRST_POWER = new Milestone("tutorial/first_power", "First power", "Première énergie");
    private static final Milestone WATER_POWER = new Milestone("tutorial/water_power", "Water power", "La force de l'eau");
    private static final Milestone FIRST_AUTOMATION = new Milestone("tutorial/first_automation", "First automation", "Première automatisation");
    private static final Milestone FIRST_ELECTRICITY = new Milestone("tutorial/first_electricity", "First electricity", "Première électricité");
    private static final Milestone ORE_DOUBLING = new Milestone("tutorial/ore_doubling", "Ore doubling", "Doubler ses minerais");
    private static final Milestone FIRST_STORAGE = new Milestone("tutorial/first_storage", "First storage network", "Premier stockage en réseau");

    private final PackOutput output;

    public KeystoneRecipeProvider(PackOutput output) {
        this.output = output;
    }

    static List<Keystone> keystones() {
        return List.of(
                new Keystone("create:crafting/kinetics/hand_crank", List.of("create"), FIRST_POWER, "create:hand_crank",
                        new String[]{"CCC", "  A"}, key('A', item("create:andesite_alloy"), 'C', tag("minecraft:planks"))),
                new Keystone("create:crafting/kinetics/water_wheel", List.of("create"), WATER_POWER, "create:water_wheel",
                        new String[]{"TTT", "THT", "TTT"}, key('H', own("bushed_hub"), 'T', own("tarred_plank"))),
                new Keystone("create:crafting/kinetics/mechanical_press", List.of("create"), FIRST_AUTOMATION, "create:mechanical_press",
                        new String[]{"S", "C", "G"},
                        key('C', item("create:andesite_casing"), 'G', own("steel_gear"), 'S', item("create:shaft"))),
                new Keystone("create:crafting/kinetics/mechanical_mixer", List.of("create"), FIRST_AUTOMATION, "create:mechanical_mixer",
                        new String[]{"G", "C", "W"},
                        key('C', item("create:andesite_casing"), 'G', own("steel_gear"), 'W', item("create:whisk"))),
                new Keystone("mekanismgenerators:generator/heat", List.of("mekanismgenerators"), FIRST_ELECTRICITY,
                        "mekanismgenerators:heat_generator", new String[]{"III", "WOW", "TFT"},
                        key('F', item("minecraft:furnace"), 'I', tag("c:ingots/iron"), 'O', tag("c:ingots/osmium"),
                                'T', own("thermopile"), 'W', tag("minecraft:planks"))),
                new Keystone("mekanism:enrichment_chamber", List.of("mekanism"), ORE_DOUBLING, "mekanism:enrichment_chamber",
                        new String[]{"ACA", "JXJ", "ACA"},
                        key('A', tag("mekanism:alloys/basic"), 'C', tag("c:circuits/basic"), 'J', own("crusher_jaw"),
                                'X', item("mekanism:steel_casing"))),
                new Keystone("ae2:network/blocks/storage_drive", List.of("ae2"), FIRST_STORAGE, "ae2:drive",
                        new String[]{"aba", "cdc", "aba"},
                        key('a', tag("c:ingots/iron"), 'b', item("ae2:engineering_processor"), 'c', item("ae2:fluix_glass_cable"),
                                'd', own("crystal_detector"))));
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        var data = output.getOutputFolder(PackOutput.Target.DATA_PACK);
        return CompletableFuture.allOf(keystones().stream().map(keystone -> {
            String[] id = keystone.id().split(":", 2);
            return DataProvider.saveStable(cache, json(keystone), data.resolve(id[0] + "/recipe/" + id[1] + ".json"));
        }).toArray(CompletableFuture[]::new));
    }

    @Override
    public String getName() {
        return "Arffornia keystone recipes";
    }

    private static JsonObject json(Keystone keystone) {
        JsonObject json = new JsonObject();
        JsonArray conditions = new JsonArray();
        for (String mod : keystone.mods()) {
            JsonObject loaded = new JsonObject();
            loaded.addProperty("type", "neoforge:mod_loaded");
            loaded.addProperty("modid", mod);
            conditions.add(loaded);
        }
        json.add("neoforge:conditions", conditions);
        json.addProperty("type", Arffornia.MODID + ":staged");
        json.addProperty("gate", Stages.milestoneStage(keystone.milestone().key()));
        JsonObject title = new JsonObject();
        title.addProperty("en", keystone.milestone().en());
        title.addProperty("fr", keystone.milestone().fr());
        json.add("title", title);
        JsonObject recipe = new JsonObject();
        recipe.addProperty("type", "minecraft:crafting_shaped");
        recipe.addProperty("category", "misc");
        JsonObject key = new JsonObject();
        keystone.key().forEach((symbol, ingredient) -> key.add(String.valueOf(symbol), ingredient));
        recipe.add("key", key);
        JsonArray pattern = new JsonArray();
        for (String row : keystone.pattern()) {
            pattern.add(row);
        }
        recipe.add("pattern", pattern);
        JsonObject result = new JsonObject();
        result.addProperty("count", 1);
        result.addProperty("id", keystone.result());
        recipe.add("result", result);
        json.add("recipe", recipe);
        return json;
    }

    private static Map<Character, JsonObject> key(Object... pairs) {
        Map<Character, JsonObject> key = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            key.put((Character) pairs[i], (JsonObject) pairs[i + 1]);
        }
        return key;
    }

    private static JsonObject item(String id) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("item", id);
        return ingredient;
    }

    private static JsonObject own(String path) {
        return item(Arffornia.MODID + ":" + path);
    }

    private static JsonObject tag(String id) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("tag", id);
        return ingredient;
    }
}
