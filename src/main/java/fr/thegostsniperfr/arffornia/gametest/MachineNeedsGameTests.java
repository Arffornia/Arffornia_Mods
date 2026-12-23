package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.recipe.MachineNeeds;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** What a machine's screen asks for, against the shipped Smelter recipes. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class MachineNeedsGameTests {
    private static final String PLATFORM = "platform";

    private MachineNeedsGameTests() {
    }

    /** Only the shipped recipes: other tests register theirs in the same world. */
    private static Optional<MachineNeeds> smelterNeeds(GameTestHelper helper, List<ItemStack> inMachine, List<ItemStack> carried, Predicate<MachineRecipe> isUnlocked) {
        var shipped = helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.id().getNamespace().equals(Arffornia.MODID) && holder.id().getPath().startsWith("smelter/")).toList();
        return MachineNeeds.of(shipped, MachineTypes.SMELTER.id(), false, inMachine, carried, isUnlocked);
    }

    private static RecipeHolder<MachineRecipe> recipe(String name, List<SizedIngredient> ingredients) {
        return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, name), new MachineRecipe(MachineTypes.SMELTER.id(), Optional.empty(),
                ingredients, List.of(), List.of(new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get())), List.of(), 0, 200));
    }

    private static void assertShown(GameTestHelper helper, Optional<MachineNeeds> needs, List<ItemStack> carried, ItemStack... expected) {
        List<ItemStack> shown = needs.map(found -> found.shown(carried)).orElseThrow();
        helper.assertTrue(ItemStack.listMatches(shown, Arrays.asList(expected)), "Should ask for " + Arrays.toString(expected) + ", asks for " + shown);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anEmptySmelterAsksForTheIngotsAndCharcoalOfItsRecipe(GameTestHelper helper) {
        assertShown(helper, smelterNeeds(helper, List.of(ItemStack.EMPTY), List.of(), recipe -> true), List.of(),
                new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.CHARCOAL, 1));
    }

    @GameTest(template = PLATFORM)
    public static void theSmelterAsksForTheRecipeThePlayerCarriesTheIngredientsOf(GameTestHelper helper) {
        List<ItemStack> carried = List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2), new ItemStack(Items.CLAY_BALL));

        assertShown(helper, smelterNeeds(helper, List.of(), carried, recipe -> true), carried,
                new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2), new ItemStack(Items.CLAY_BALL));
    }

    @GameTest(template = PLATFORM)
    public static void theSmelterAsksOnlyForWhatIsStillMissing(GameTestHelper helper) {
        assertShown(helper, smelterNeeds(helper, List.of(new ItemStack(Items.IRON_INGOT)), List.of(), recipe -> true), List.of(),
                new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.CHARCOAL, 1));
    }

    @GameTest(template = PLATFORM)
    public static void theSmelterAsksForAnUnlockedRecipeFirst(GameTestHelper helper) {
        Predicate<MachineRecipe> crucibleOnly = recipe -> recipe.mainResult().is(ModItems.CRUCIBLE_STEEL_INGOT.get());

        assertShown(helper, smelterNeeds(helper, List.of(), List.of(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.CHARCOAL)), crucibleOnly), List.of(),
                new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2), new ItemStack(Items.CLAY_BALL));
    }

    @GameTest(template = PLATFORM)
    public static void noRecipeTakesRawIron(GameTestHelper helper) {
        helper.assertTrue(smelterNeeds(helper, List.of(new ItemStack(Items.RAW_IRON, 8)), List.of(), recipe -> true).isEmpty(), "Raw iron should be refused");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aChargeTheSmelterRunsIsShownWhateverElseLiesInItsSlots(GameTestHelper helper) {
        List<ItemStack> charge = List.of(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.CHARCOAL), new ItemStack(Items.DIRT));
        List<ItemStack> carried = List.of(new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2), new ItemStack(Items.CLAY_BALL));

        Optional<MachineNeeds> needs = smelterNeeds(helper, charge, carried, recipe -> true);

        helper.assertTrue(needs.isPresent() && needs.get().missing().isEmpty() && needs.get().recipe().value().mainResult().is(ModItems.BLISTER_STEEL_INGOT.get()),
                "Should show blister steel, shows " + needs);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aChargeTheSmelterRunsKeepsItsRecipeWhateverThePlayerCarries(GameTestHelper helper) {
        List<ItemStack> charge = List.of(new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 4), new ItemStack(Items.CLAY_BALL, 2));
        SizedIngredient steel = SizedIngredient.of(ModItems.BLISTER_STEEL_INGOT.get(), 2);
        SizedIngredient clay = SizedIngredient.of(Items.CLAY_BALL, 1);
        List<RecipeHolder<MachineRecipe>> recipes = List.of(recipe("a_with_coal", List.of(steel, clay, SizedIngredient.of(Items.COAL, 1))),
                recipe("b_plain", List.of(steel, clay)));

        Optional<MachineNeeds> needs = MachineNeeds.of(recipes, MachineTypes.SMELTER.id(), false, charge, List.of(new ItemStack(Items.COAL)), recipe -> true);

        helper.assertTrue(needs.orElseThrow().recipe().id().getPath().equals("b_plain"), "Should show the recipe it runs, shows " + needs);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aFullChargeNeedsNothingMore(GameTestHelper helper) {
        List<ItemStack> charge = List.of(new ItemStack(Items.CHARCOAL, 3), new ItemStack(Items.IRON_INGOT, 5));

        helper.assertTrue(smelterNeeds(helper, charge, List.of(), recipe -> true).orElseThrow().missing().isEmpty(), "Nothing should be missing");
        helper.succeed();
    }
}
