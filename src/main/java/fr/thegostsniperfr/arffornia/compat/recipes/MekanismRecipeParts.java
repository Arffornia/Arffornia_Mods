package fr.thegostsniperfr.arffornia.compat.recipes;

import fr.thegostsniperfr.arffornia.recipe.choice.RecipePart;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeReader;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.recipes.ItemStackChemicalToItemStackRecipe;
import mekanism.api.recipes.ItemStackToChemicalRecipe;
import mekanism.api.recipes.MekanismRecipeTypes;
import mekanism.api.recipes.ingredients.ChemicalStackIngredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** What the Metallurgic Infuser spends; only called with Mekanism loaded. */
public final class MekanismRecipeParts {
    private MekanismRecipeParts() {
    }

    public static boolean reads(Recipe<?> recipe) {
        return recipe instanceof ItemStackChemicalToItemStackRecipe && recipe.getType() == MekanismRecipeTypes.TYPE_METALLURGIC_INFUSING.get();
    }

    public static Optional<List<RecipePart>> of(Recipe<?> recipe, RecipeManager recipes) {
        ItemStackChemicalToItemStackRecipe infusing = (ItemStackChemicalToItemStackRecipe) recipe;
        SizedIngredient item = infusing.getItemInput().ingredient();
        return RecipeReader.allOf(List.of(RecipeReader.items(item.ingredient(), item.count(), false), asItem(infusing.getChemicalInput(), recipes)));
    }

    /** The infusion as the item a player puts in for it: 10 mB of redstone is one redstone dust. The item that gives least comes first, the plain one before the enriched. */
    private static Optional<RecipePart> asItem(ChemicalStackIngredient infusion, RecipeManager recipes) {
        return recipes.getAllRecipesFor(MekanismRecipeTypes.TYPE_CHEMICAL_CONVERSION.get()).stream()
                .sorted(Comparator.comparingLong(conversion -> given(conversion).getAmount()))
                .filter(conversion -> infusion.testType(given(conversion)) && infusion.amount() % given(conversion).getAmount() == 0)
                .findFirst()
                .flatMap(conversion -> {
                    SizedIngredient fed = conversion.value().getInput().ingredient();
                    return RecipeReader.items(fed.ingredient(), infusion.amount() / given(conversion).getAmount() * fed.count(), false);
                });
    }

    private static ChemicalStack given(RecipeHolder<ItemStackToChemicalRecipe> conversion) {
        return conversion.value().getOutputDefinition().getFirst();
    }
}
