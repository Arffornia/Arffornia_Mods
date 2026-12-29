package fr.thegostsniperfr.arffornia.compat.recipes;

import appeng.recipes.handlers.InscriberProcessType;
import appeng.recipes.handlers.InscriberRecipe;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipePart;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeReader;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** What AE2's Inscriber spends; only called with AE2 loaded. */
public final class Ae2RecipeParts {
    private Ae2RecipeParts() {
    }

    public static boolean reads(Recipe<?> recipe) {
        return recipe instanceof InscriberRecipe;
    }

    public static Optional<List<RecipePart>> of(Recipe<?> recipe) {
        InscriberRecipe inscriber = (InscriberRecipe) recipe;
        // Its other mode only prints a plate on the middle item and keeps the plate.
        boolean keepsPlates = inscriber.getProcessType() == InscriberProcessType.INSCRIBE;
        List<Optional<RecipePart>> plates = Stream.of(inscriber.getTopOptional(), inscriber.getBottomOptional()).filter(plate -> plate != Ingredient.EMPTY)
                .map(plate -> RecipeReader.items(plate, 1, keepsPlates)).toList();
        return RecipeReader.allOf(Stream.concat(Stream.of(RecipeReader.items(inscriber.getMiddleInput(), 1, false)), plates.stream()).toList());
    }
}
