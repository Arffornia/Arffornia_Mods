package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.graph.PackChanges;
import fr.thegostsniperfr.arffornia.graph.RecipeGraphDump;
import fr.thegostsniperfr.arffornia.recipe.pack.RecipePack;
import fr.thegostsniperfr.arffornia.progression.Stages;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import com.mojang.serialization.JsonOps;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RecipeGraphDumpGameTests {

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void dumpWritesEveryRecipeWithItsTypeAndCodecJson(GameTestHelper helper) {
        try {
            Path dir = Files.createTempDirectory("arffornia-dump");
            RecipeGraphDump.Result result = RecipeGraphDump.write(helper.getLevel().getServer(), dir);

            List<String> lines = Files.readAllLines(dir.resolve("recipes.jsonl"));
            helper.assertTrue(lines.size() == result.recipes(), "one line per recipe");
            JsonObject torch = lines.stream()
                    .map(line -> JsonParser.parseString(line).getAsJsonObject())
                    .filter(row -> row.get("id").getAsString().equals("minecraft:torch"))
                    .findFirst().orElseThrow();
            helper.assertTrue(torch.get("type").getAsString().equals("minecraft:crafting"), "torch is a crafting recipe");
            helper.assertTrue(torch.getAsJsonObject("result").get("item").getAsString().equals("minecraft:torch"), "torch result");
            helper.assertTrue(torch.has("json"), "codec JSON present");
            helper.assertTrue(Files.readString(dir.resolve("tags.json")).contains("minecraft:planks"), "item tags written");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("dump failed: " + e.getMessage());
        }
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void dumpWritesTheOriginalRecipeOfAStagedOneWithItsGate(GameTestHelper helper) {
        StagedCraftingGameTests.installTestRecipes(helper.getLevel().getServer());
        try {
            Path dir = Files.createTempDirectory("arffornia-dump");
            RecipeGraphDump.write(helper.getLevel().getServer(), dir);

            Map<String, JsonObject> rows = Files.readAllLines(dir.resolve("recipes.jsonl")).stream()
                    .map(line -> JsonParser.parseString(line).getAsJsonObject())
                    .collect(Collectors.toMap(row -> row.get("id").getAsString(), row -> row));
            assertOriginal(helper, rows.get(StagedCraftingGameTests.MILESTONE_RECIPE.toString()), "minecraft:crafting_shapeless",
                    Stages.milestoneStage(StagedCraftingGameTests.MILESTONE_KEY));
            assertOriginal(helper, rows.get(StagedCraftingGameTests.STAGE_RECIPE.toString()), "minecraft:crafting_shaped", Stages.stage(2));
            helper.succeed();
        } catch (IOException e) {
            helper.fail("dump failed: " + e.getMessage());
        }
    }

    private static void assertOriginal(GameTestHelper helper, JsonObject row, String serializer, String gate) {
        helper.assertTrue(row != null, "staged recipe dumped");
        helper.assertValueEqual(row.get("serializer").getAsString(), serializer, "serializer of the original recipe");
        helper.assertValueEqual(row.getAsJsonObject("json").get("type").getAsString(), serializer, "codec JSON of the original recipe");
        helper.assertValueEqual(row.get("staged_gate").getAsString(), gate, "gate of the staged lock");
    }

    private static final String BASE_SHAPELESS = """
            {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "minecraft:dirt"}], "result": {"id": "minecraft:diamond"}}""";
    private static final String BASE_SHAPED = """
            {"type": "minecraft:crafting_shaped", "key": {"d": {"item": "minecraft:dirt"}}, "pattern": ["dd", "dd"], "result": {"id": "minecraft:emerald"}}""";
    private static final String DISABLED = """
            {"neoforge:conditions": [{"type": "neoforge:false"}]}""";
    private static final String STAGED_EQUIVALENT = """
            {"type": "arffornia:staged", "gate": "arffornia:milestone/test/pack", "recipe":
             {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "minecraft:stone"}], "result": {"id": "minecraft:emerald"}}}""";
    private static final ResourceLocation BANNED = ResourceLocation.fromNamespaceAndPath("arfpacktest", "banned");
    private static final ResourceLocation BANNED_NOTHING = ResourceLocation.fromNamespaceAndPath("arfpacktest", "banned_nothing");
    private static final ResourceLocation REPLACED = ResourceLocation.fromNamespaceAndPath("arfpacktest", "replaced");
    private static final ResourceLocation ADDED = ResourceLocation.fromNamespaceAndPath("arfpacktest", "added");
    private static final ResourceLocation UNTOUCHED = ResourceLocation.fromNamespaceAndPath("arfpacktest", "untouched");

    /** A mod pack and the website recipe pack on top of it: one ban, one ban of a disabled recipe, one staged replacement, one addition. */
    private static PackChanges websitePackChanges(MinecraftServer server) throws IOException {
        Path root = Files.createTempDirectory("arffornia-packs");
        Path base = root.resolve("base");
        Path website = root.resolve("website");
        writeRecipe(base, BANNED, BASE_SHAPELESS);
        writeRecipe(base, BANNED_NOTHING, DISABLED);
        writeRecipe(base, REPLACED, BASE_SHAPED);
        writeRecipe(base, UNTOUCHED, BASE_SHAPELESS);
        writeRecipe(website, BANNED, DISABLED);
        writeRecipe(website, BANNED_NOTHING, DISABLED);
        writeRecipe(website, REPLACED, STAGED_EQUIVALENT);
        writeRecipe(website, ADDED, BASE_SHAPELESS);
        RegistryOps<JsonElement> ops = new ConditionalOps<>(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), ICondition.IContext.EMPTY);
        try (MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(pathPack("mod/base", base), pathPack(RecipePack.ID, website)))) {
            return PackChanges.read(resources, RecipePack.ID, Set.of(REPLACED, ADDED, UNTOUCHED), ops);
        }
    }

    private static PathPackResources pathPack(String id, Path root) {
        return new PathPackResources(new PackLocationInfo(id, Component.empty(), PackSource.DEFAULT, Optional.empty()), root);
    }

    private static void writeRecipe(Path pack, ResourceLocation id, String json) throws IOException {
        Path file = pack.resolve("data").resolve(id.getNamespace()).resolve("recipe").resolve(id.getPath() + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void packChangesTellBansFromReplacementsAndKeepTheOriginals(GameTestHelper helper) {
        try {
            PackChanges changes = websitePackChanges(helper.getLevel().getServer());

            helper.assertValueEqual(changes.banned().keySet(), Set.of(BANNED, BANNED_NOTHING), "ids the pack disabled");
            helper.assertValueEqual(changes.written().keySet(), Set.of(REPLACED, ADDED), "ids the pack wrote and the game loaded");
            helper.assertValueEqual(changes.banned().get(BANNED).reason(), "banned", "reason of a ban");
            helper.assertValueEqual(resultOf(helper, changes.banned().get(BANNED).original()), "minecraft:diamond", "recipe a ban disabled");
            helper.assertTrue(changes.banned().get(BANNED_NOTHING).original().isEmpty(), "a ban over a disabled recipe disables nothing");
            helper.assertValueEqual(resultOf(helper, changes.written().get(REPLACED).original()), "minecraft:emerald", "recipe a staged one replaced");
            helper.assertValueEqual(String.valueOf(BuiltInRegistries.RECIPE_SERIALIZER.getKey(
                    changes.written().get(REPLACED).original().orElseThrow().getSerializer())), "minecraft:crafting_shaped", "the original, not the equivalent");
            helper.assertTrue(changes.written().get(ADDED).original().isEmpty(), "an added recipe replaced nothing");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("packs failed: " + e.getMessage());
        }
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void dumpMarksPackRowsAndListsBansWithTheRecipeTheyDisabled(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        StagedCraftingGameTests.installTestRecipes(server);
        try {
            PackChanges website = websitePackChanges(server);
            // The staged test recipe stands for the pack's REPLACED row: the dump marks loaded ids the pack wrote.
            PackChanges changes = new PackChanges(Map.of(StagedCraftingGameTests.MILESTONE_RECIPE, website.written().get(REPLACED)), website.banned());
            Path dir = Files.createTempDirectory("arffornia-dump");
            RecipeGraphDump.write(server, dir, changes, true);

            Map<String, JsonObject> rows = Files.readAllLines(dir.resolve("recipes.jsonl")).stream()
                    .map(line -> JsonParser.parseString(line).getAsJsonObject())
                    .collect(Collectors.toMap(row -> row.get("id").getAsString(), row -> row));
            JsonObject staged = rows.get(StagedCraftingGameTests.MILESTONE_RECIPE.toString());
            helper.assertTrue(staged.get("from_pack").getAsBoolean(), "a row the pack wrote is marked");
            helper.assertValueEqual(staged.getAsJsonObject("pack_original").get("serializer").getAsString(), "minecraft:crafting_shaped", "the replaced original");
            helper.assertTrue(staged.has("staged_gate"), "the pack row keeps its gate");
            helper.assertTrue(!rows.get("minecraft:torch").has("from_pack"), "a row the pack did not write is not marked");
            Map<String, JsonObject> banned = Files.readAllLines(dir.resolve("banned.jsonl")).stream()
                    .map(line -> JsonParser.parseString(line).getAsJsonObject())
                    .collect(Collectors.toMap(row -> row.get("id").getAsString(), row -> row));
            helper.assertValueEqual(banned.keySet(), Set.of(BANNED.toString(), BANNED_NOTHING.toString()), "banned ids");
            helper.assertValueEqual(banned.get(BANNED.toString()).getAsJsonObject("pack_original").getAsJsonObject("result").get("item").getAsString(),
                    "minecraft:diamond", "the recipe a ban disabled");
            helper.assertTrue(!banned.get(BANNED_NOTHING.toString()).has("pack_original"), "a ban that disabled nothing has no original");
            JsonObject pack = JsonParser.parseString(Files.readString(dir.resolve("summary.json"))).getAsJsonObject().getAsJsonObject("pack");
            helper.assertValueEqual(pack.get("banned").getAsInt(), 2, "summary counts the bans");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("dump failed: " + e.getMessage());
        }
    }

    private static String resultOf(GameTestHelper helper, Optional<Recipe<?>> recipe) {
        helper.assertTrue(recipe.isPresent(), "original recipe read");
        return BuiltInRegistries.ITEM.getKey(
                recipe.get().getResultItem(helper.getLevel().registryAccess()).getItem()).toString();
    }
}
