package fr.thegostsniperfr.arffornia.recipe.choice;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** The items one of our recipes makes that the loaded recipes also make another way. */
public final class RecipeChoices {
    private RecipeChoices() {
    }

    /** Goes through every loaded recipe: once per reload, not per frame. */
    public static List<RecipeChoice> all(RecipeManager recipes, HolderLookup.Provider registries) {
        return among(recipes, registries, item -> true);
    }

    public static List<RecipeChoice> of(Item item, RecipeManager recipes, HolderLookup.Provider registries) {
        return among(recipes, registries, item::equals);
    }

    private static List<RecipeChoice> among(RecipeManager recipes, HolderLookup.Provider registries, Predicate<Item> isAsked) {
        Map<Item, List<RecipeHolder<?>>> byItem = new LinkedHashMap<>();
        for (RecipeHolder<?> holder : recipes.getOrderedRecipes()) {
            ItemStack result = RecipeResults.of(holder, registries);
            if (!result.isEmpty() && isAsked.test(result.getItem())) {
                byItem.computeIfAbsent(result.getItem(), item -> new ArrayList<>()).add(holder);
            }
        }
        List<RecipeChoice> choices = new ArrayList<>();
        byItem.forEach((item, holders) -> {
            if (holders.size() > 1 && holders.stream().anyMatch(holder -> isOurs(holder.id()))) {
                List<RecipeWay> ways = holders.stream().flatMap(holder -> RecipeReader.read(holder, recipes, registries).stream()).toList();
                if (ways.stream().anyMatch(way -> isOurs(way.recipe()))) {
                    choices.addAll(RecipeChoice.among(item, ways));
                }
            }
        });
        return List.copyOf(choices);
    }

    private static boolean isOurs(ResourceLocation recipe) {
        return recipe.getNamespace().equals(Arffornia.MODID);
    }
}
