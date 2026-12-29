package fr.thegostsniperfr.arffornia.compat.recipes;

import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipePart;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeReader;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** What Create's machines spend; only called with Create loaded. */
public final class CreateRecipeParts {
    /** The shaft-driven machines whose JEI page has the name of their recipe type and that keep none of their parts. */
    private static final Set<String> READ = Set.of("mixing", "pressing", "milling", "crushing");

    private CreateRecipeParts() {
    }

    public static boolean reads(Recipe<?> recipe) {
        return recipe instanceof ProcessingRecipe<?, ?> processing && READ.contains(processing.getTypeInfo().getId().getPath());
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
