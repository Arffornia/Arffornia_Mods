package fr.thegostsniperfr.arffornia.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/** What recipes make, for the code that goes through every recipe of the pack. */
public final class RecipeResults {
    private RecipeResults() {
    }

    public static ItemStack of(RecipeHolder<?> recipe, HolderLookup.Provider registries) {
        return recipe.value().getResultItem(registries);
    }

    public static Set<Item> madeBy(Collection<? extends RecipeHolder<?>> recipes, HolderLookup.Provider registries) {
        return recipes.stream().map(recipe -> of(recipe, registries)).filter(result -> !result.isEmpty()).map(ItemStack::getItem)
                .collect(Collectors.toUnmodifiableSet());
    }
}
