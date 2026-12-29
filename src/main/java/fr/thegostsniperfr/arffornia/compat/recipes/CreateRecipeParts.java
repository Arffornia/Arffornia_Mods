package fr.thegostsniperfr.arffornia.compat.recipes;

import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipePart;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeReader;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** What Create's machines spend; only called with Create loaded. */
public final class CreateRecipeParts {
    private CreateRecipeParts() {
    }

    public static boolean reads(Recipe<?> recipe) {
        return recipe instanceof ProcessingRecipe<?, ?>;
    }

    public static Optional<List<RecipePart>> of(Recipe<?> recipe) {
        ProcessingRecipe<?, ?> processing = (ProcessingRecipe<?, ?>) recipe;
        boolean givesOneThing = processing.getRollableResults().size() == 1 && processing.getRollableResults().getFirst().getChance() >= 1
                && processing.getFluidResults().isEmpty();
        if (!givesOneThing) {
            return Optional.empty();
        }
        List<Optional<RecipePart>> parts = new ArrayList<>();
        processing.getIngredients().forEach(ingredient -> parts.add(RecipeReader.items(ingredient, 1, false)));
        processing.getFluidIngredients().forEach(fluid -> parts.add(RecipeReader.fluids(fluid.getMatchingFluidStacks(), fluid.getRequiredAmount())));
        return RecipeReader.allOf(parts);
    }
}
