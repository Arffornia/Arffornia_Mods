package fr.thegostsniperfr.arffornia.recipe.staged;

import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.Map;

/** A staged crafting recipe of any kind but shaped (shapeless, or a mod's own crafting type). */
public record StagedDelegatingRecipe(String gate, Map<String, String> title, CraftingRecipe inner) implements StagedCraftingRecipe {
    public StagedDelegatingRecipe {
        title = Map.copyOf(title);
    }

    @Override
    public CraftingBookCategory category() {
        return inner.category();
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return inner.matches(input, level) && StagedCraftingRecipe.allowsCurrentCrafter(gate);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return inner.assemble(input, registries);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return inner.canCraftInDimensions(width, height);
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return inner.getResultItem(registries);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return inner.getRemainingItems(input);
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return inner.getIngredients();
    }

    @Override
    public boolean isSpecial() {
        return inner.isSpecial();
    }

    @Override
    public boolean showNotification() {
        return inner.showNotification();
    }

    @Override
    public String getGroup() {
        return inner.getGroup();
    }

    @Override
    public ItemStack getToastSymbol() {
        return inner.getToastSymbol();
    }

    @Override
    public boolean isIncomplete() {
        return inner.isIncomplete();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.STAGED_SERIALIZER.get();
    }
}
