package fr.thegostsniperfr.arffornia.recipe.choice;

import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * One recipe of an item, read into the parts it spends.
 *
 * @param recipe the loaded recipe
 * @param runBy  the machine of ours, or the recipe type of another mod: also the name of its JEI page
 * @param made   how many one craft gives
 */
public record RecipeWay(ResourceLocation recipe, ResourceLocation runBy, List<RecipePart> parts, int made) {
    public RecipeWay {
        parts = List.copyOf(parts);
    }

    public boolean isByHand() {
        return runBy.equals(ResourceLocation.withDefaultNamespace("crafting"));
    }

    /** What it takes to make {@code count}, a multiple of {@link #made}. */
    public List<RecipePart> partsFor(int count) {
        return parts.stream().map(part -> part.isKept() ? part : part.withAmount(part.amount() * (count / made))).toList();
    }
}
