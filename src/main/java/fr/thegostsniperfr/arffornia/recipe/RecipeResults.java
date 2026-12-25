package fr.thegostsniperfr.arffornia.recipe;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * What recipes make, for the code that goes through every recipe of the pack: one of another mod that throws when asked
 * must not take the game down with it.
 */
public final class RecipeResults {
    /** Filled from the client and the server thread. */
    private static final Set<ResourceLocation> FAULTY = ConcurrentHashMap.newKeySet();

    private RecipeResults() {
    }

    /** Empty for a recipe that throws, which is logged once. */
    public static ItemStack of(RecipeHolder<?> recipe, HolderLookup.Provider registries) {
        try {
            ItemStack result = recipe.value().getResultItem(registries);
            return result == null ? ItemStack.EMPTY : result;
        } catch (RuntimeException | LinkageError e) {
            if (FAULTY.add(recipe.id())) {
                Arffornia.LOGGER.warn("Recipe {} throws when asked for its result, passed over", recipe.id(), e);
            }
            return ItemStack.EMPTY;
        }
    }

    public static Set<Item> madeBy(Collection<? extends RecipeHolder<?>> recipes, HolderLookup.Provider registries) {
        return recipes.stream().map(recipe -> of(recipe, registries)).filter(result -> !result.isEmpty()).map(ItemStack::getItem)
                .collect(Collectors.toUnmodifiableSet());
    }
}
