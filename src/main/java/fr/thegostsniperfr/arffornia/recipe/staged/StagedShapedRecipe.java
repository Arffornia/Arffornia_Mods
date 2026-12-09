package fr.thegostsniperfr.arffornia.recipe.staged;

import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import java.util.Map;

/** A staged shaped recipe. It extends {@link ShapedRecipe} because the recipe book places a shaped grid only for that class. */
public final class StagedShapedRecipe extends ShapedRecipe implements StagedCraftingRecipe {
    private final String gate;
    private final Map<String, String> title;
    private final ShapedRecipe inner;

    StagedShapedRecipe(String gate, Map<String, String> title, ShapedRecipe inner) {
        super(inner.getGroup(), inner.category(), inner.pattern, inner.getResultItem(RegistryAccess.EMPTY), inner.showNotification());
        this.gate = gate;
        this.title = Map.copyOf(title);
        this.inner = inner;
    }

    @Override
    public String gate() {
        return gate;
    }

    @Override
    public Map<String, String> title() {
        return title;
    }

    @Override
    public CraftingRecipe inner() {
        return inner;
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
    public boolean canCraftInDimensions(int width, int height) {
        return inner.canCraftInDimensions(width, height);
    }

    @Override
    public int getWidth() {
        return inner.getWidth();
    }

    @Override
    public int getHeight() {
        return inner.getHeight();
    }

    @Override
    public boolean isIncomplete() {
        return inner.isIncomplete();
    }

    @Override
    public boolean isSpecial() {
        return inner.isSpecial();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.STAGED_SERIALIZER.get();
    }
}
