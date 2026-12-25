package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The tracker's {@code "progress": "recipe:<item>"} (spec 023 first steps): what the player has and still needs for the
 * crafting-table recipe of that item, and its 3x3 grid, read from the recipes at runtime, so a new recipe needs no tutorial change (D9).
 */
public final class RecipeProgress {
    public static final String PREFIX = "recipe:";

    /** One ingredient kind: its icon, how many the inventory holds (capped at the need) and how many the recipe needs. */
    public record Need(ItemStack icon, int have, int need) {
        public boolean done() {
            return have >= need;
        }
    }

    /** The last recipe found: the tracker asks for it several times a frame, among thousands. */
    private static RecipeHolder<CraftingRecipe> known;
    private static String knownProgress = "";

    private RecipeProgress() {
    }

    static void forget() {
        knownProgress = "";
    }

    public static boolean isRecipe(String progress) {
        return progress.startsWith(PREFIX);
    }

    /** Empty once the player holds the item: "0 / 4" would send them back for ingredients they no longer need. */
    public static List<Need> of(String progress, Player player) {
        Optional<RecipeHolder<CraftingRecipe>> found = recipe(progress, player);
        if (found.isEmpty() || player.getInventory().contains(made -> made.is(resultItem(found.get(), player)))) {
            return List.of();
        }
        Map<Ingredient, Integer> needs = new LinkedHashMap<>();
        for (Ingredient ingredient : found.get().value().getIngredients()) {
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

    /** The 3x3 crafting grid of the recipe, row by row, {@link ItemStack#EMPTY} where a slot stays free; empty without a recipe. */
    public static List<ItemStack> grid(String progress, Player player) {
        Optional<RecipeHolder<CraftingRecipe>> found = recipe(progress, player);
        if (found.isEmpty()) {
            return List.of();
        }
        CraftingRecipe recipe = found.get().value();
        List<Ingredient> ingredients = recipe.getIngredients();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        List<ItemStack> cells = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        for (int i = 0; i < ingredients.size() && i < 9; i++) {
            ItemStack[] items = ingredients.get(i).getItems();
            if (items.length > 0) {
                cells.set(i / width * 3 + i % width, items[0]);
            }
        }
        return cells;
    }

    private static Optional<RecipeHolder<CraftingRecipe>> recipe(String progress, Player player) {
        ResourceLocation item = ResourceLocation.tryParse(progress.substring(PREFIX.length()));
        if (item == null) {
            return Optional.empty();
        }
        if (progress.equals(knownProgress)) {
            return Optional.of(known);
        }
        for (RecipeHolder<CraftingRecipe> holder : player.level().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (BuiltInRegistries.ITEM.getKey(resultItem(holder, player)).equals(item)) {
                knownProgress = progress;
                known = holder;
                return Optional.of(holder);
            }
        }
        return Optional.empty();
    }

    private static Item resultItem(RecipeHolder<CraftingRecipe> recipe, Player player) {
        return RecipeResults.of(recipe, player.level().registryAccess()).getItem();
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
