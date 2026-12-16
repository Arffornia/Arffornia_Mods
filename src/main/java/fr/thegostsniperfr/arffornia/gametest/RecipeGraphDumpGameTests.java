package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.graph.RecipeGraphDump;
import fr.thegostsniperfr.arffornia.progression.Stages;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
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
}
