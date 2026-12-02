package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The tracker's {@code "progress": "recipe:<item>"} (spec 023 first steps): what the player has and still needs for the
 * crafting-table recipe of that item, read from the recipes at runtime, so a new recipe needs no tutorial change (D9).
 */
public final class RecipeProgress {
    public static final String PREFIX = "recipe:";

    /** One ingredient kind: its icon, how many the inventory holds (capped at the need) and how many the recipe needs. */
    public record Need(ItemStack icon, int have, int need) {
        public boolean done() {
            return have >= need;
        }
    }

    private RecipeProgress() {
    }

    public static boolean isRecipe(String progress) {
        return progress.startsWith(PREFIX);
    }

    public static List<Need> of(String progress, Player player) {
        ResourceLocation item = ResourceLocation.tryParse(progress.substring(PREFIX.length()));
        if (item == null) {
            return List.of();
        }
        for (RecipeHolder<?> holder : player.level().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!BuiltInRegistries.ITEM.getKey(holder.value().getResultItem(player.level().registryAccess()).getItem()).equals(item)) {
                continue;
            }
            Map<Ingredient, Integer> needs = new LinkedHashMap<>();
            for (Ingredient ingredient : holder.value().getIngredients()) {
                if (!ingredient.isEmpty()) {
                    needs.merge(needs.keySet().stream().filter(known -> sameItems(known, ingredient)).findFirst().orElse(ingredient), 1, Integer::sum);
                }
            }
            List<Need> list = new ArrayList<>();
            needs.forEach((ingredient, need) -> {
                int have = 0;
                for (ItemStack stack : player.getInventory().items) {
                    if (!stack.isEmpty() && ingredient.test(stack)) {
                        have += stack.getCount();
                    }
                }
                list.add(new Need(ingredient.getItems()[0], Math.min(have, need), need));
            });
            return list;
        }
        return List.of();
    }

    private static boolean sameItems(Ingredient a, Ingredient b) {
        ItemStack[] left = a.getItems();
        ItemStack[] right = b.getItems();
        if (left.length != right.length) {
            return false;
        }
        for (int i = 0; i < left.length; i++) {
            if (!ItemStack.isSameItemSameComponents(left[i], right[i])) {
                return false;
            }
        }
        return true;
    }
}
