package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoice;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoices;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipePart;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeReader;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeWay;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The choices JEI shows, computed on the recipes the pack mods really load. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RecipeChoiceGameTests {
    private static final String PLATFORM = "platform";

    @GameTest(template = PLATFORM)
    public static void theMixerSavesAnAndesiteAlloyOnTwoDriveCores(GameTestHelper helper) {
        saves(helper, "arffornia:component/drive_core_from_mixing", 2, List.of("1 create:andesite_alloy"), List.of());
    }

    @GameTest(template = PLATFORM)
    public static void theInfuserTakesOsmiumDustForTheIngotsAndSavesTheSheetOfALattice(GameTestHelper helper) {
        saves(helper, "arffornia:component/osmium_lattice_from_infusing", 1, List.of("2 mekanism:ingot_osmium", "1 create:iron_sheet"), List.of("2 mekanism:dust_osmium"));
    }

    @GameTest(template = PLATFORM)
    public static void theInscriberSavesAGlassOnALens(GameTestHelper helper) {
        saves(helper, "arffornia:component/charged_lens_from_inscriber", 1, List.of("1 minecraft:glass"), List.of());
    }

    @GameTest(template = PLATFORM)
    public static void aChargedCertusReplacesTwoGalenasAndHalvesTheRestOfADetector(GameTestHelper helper) {
        saves(helper, "arffornia:assembler/crystal_detector_certus", 2,
                List.of("2 arffornia:galena_crystal", "1 arffornia:waxed_wire", "1 arffornia:gunmetal_ingot"), List.of("1 ae2:charged_certus_quartz_crystal"));
    }

    @GameTest(template = PLATFORM)
    public static void createsPressHalvesTheIronOfASheetAndTheAssemblerCostsTheSame(GameTestHelper helper) {
        RecipeChoice assembler = choice(helper, "arffornia:assembler/iron_sheet");
        helper.assertTrue(assembler.saving().isSameCost(), "the Wrench is given back: " + assembler);

        saves(helper, "create:pressing/iron_ingot", 1, List.of("1 minecraft:iron_ingot"), List.of());
    }

    @GameTest(template = PLATFORM)
    public static void everyChoiceIsTwoLoadedRecipesOfItsItem(GameTestHelper helper) {
        List<RecipeChoice> choices = all(helper);

        helper.assertFalse(choices.isEmpty(), "the pack mods give no choice at all");
        for (RecipeChoice choice : choices) {
            for (RecipeWay way : List.of(choice.usual(), choice.other())) {
                RecipeHolder<?> loaded = helper.getLevel().getRecipeManager().byKey(way.recipe()).orElse(null);
                helper.assertTrue(loaded != null, way.recipe() + " is not loaded");
                var result = RecipeResults.of(loaded, helper.getLevel().registryAccess());
                helper.assertTrue(result.is(choice.item()) && result.getCount() == way.made(), way + " makes " + result);
            }
            helper.assertFalse(choice.usual().recipe().equals(choice.other().recipe()), "a choice with itself: " + choice);
        }
        helper.succeed();
    }

    /** The Smelter gives tar with its charcoal, so its four logs are not the price of the charcoal. */
    @GameTest(template = PLATFORM)
    public static void aRecipeThatGivesASecondThingIsNotCompared(GameTestHelper helper) {
        helper.assertTrue(all(helper).stream().noneMatch(choice -> choice.item() == Items.CHARCOAL), "charcoal is compared");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aTagNoModFillsHasNoPriceAndIsNotABarrier(GameTestHelper helper) {
        Ingredient nothing = Ingredient.of(ItemTags.create(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "gametest_no_mod_fills_it")));

        helper.assertTrue(RecipeReader.items(nothing, 1, false).isEmpty(), "read as " + RecipeReader.items(nothing, 1, false));
        helper.succeed();
    }

    private static List<RecipeChoice> all(GameTestHelper helper) {
        return RecipeChoices.all(helper.getLevel().getRecipeManager(), helper.getLevel().registryAccess());
    }

    private static RecipeChoice choice(GameTestHelper helper, String other) {
        List<RecipeChoice> all = all(helper);
        return all.stream().filter(choice -> choice.other().recipe().equals(ResourceLocation.parse(other))).findFirst()
                .orElseThrow(() -> new GameTestAssertException(other + " is not among " + all.stream().map(choice -> choice.other().recipe()).toList()));
    }

    private static void saves(GameTestHelper helper, String other, int made, List<String> less, List<String> more) {
        RecipeChoice choice = choice(helper, other);

        helper.assertValueEqual(choice.saving().made(), made, "number made of " + BuiltInRegistries.ITEM.getKey(choice.item()));
        assertParts(helper, choice.saving().less(), less);
        assertParts(helper, choice.saving().more(), more);
        helper.succeed();
    }

    /** The GameTest server has more mods than the small pack, so a tag may accept more than the item named. */
    private static void assertParts(GameTestHelper helper, List<RecipePart> parts, List<String> expected) {
        helper.assertValueEqual(parts.size(), expected.size(), "parts " + parts);
        for (String wanted : expected) {
            String[] words = wanted.split(" ");
            helper.assertTrue(parts.stream().anyMatch(part -> part.amount() == Long.parseLong(words[0]) && part.accepts().contains(words[1])), wanted + " is not in " + parts);
        }
    }
}
