package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What a machine screen can guess from the recipes the client knows: the recipe the inputs point at, the ingredients
 * still missing for it (shown as ghost items) and what it makes. A guess only, for the screen: the server picks the
 * recipe that runs.
 *
 * @param missing one stack per missing ingredient, in recipe order
 * @param results the recipe's item results, the main one first
 */
public record RecipeHints(List<ItemStack> missing, List<ItemStack> results) {
    public static final RecipeHints NONE = new RecipeHints(List.of(), List.of());

    /** The first recipe of {@code machine} (by id) that every non-empty input belongs to; none when the inputs are empty. */
    public static RecipeHints of(ResourceLocation machine, List<ItemStack> inputs) {
        if (inputs.stream().allMatch(ItemStack::isEmpty) || Minecraft.getInstance().level == null) {
            return NONE;
        }
        return Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(machine))
                .sorted(Comparator.comparing(holder -> holder.id().toString()))
                .map(RecipeHolder::value)
                .map(recipe -> match(recipe, inputs))
                .filter(hints -> hints != null)
                .findFirst()
                .orElse(NONE);
    }

    @Nullable
    private static RecipeHints match(MachineRecipe recipe, List<ItemStack> inputs) {
        List<SizedIngredient> open = new ArrayList<>(recipe.ingredients());
        for (ItemStack stack : inputs) {
            if (stack.isEmpty()) {
                continue;
            }
            SizedIngredient used = open.stream().filter(ingredient -> ingredient.ingredient().test(stack)).findFirst()
                    .orElseGet(() -> recipe.ingredients().stream().filter(ingredient -> ingredient.ingredient().test(stack)).findFirst().orElse(null));
            if (used == null) {
                return null;
            }
            open.remove(used);
        }
        List<ItemStack> missing = new ArrayList<>();
        for (SizedIngredient ingredient : open) {
            ItemStack[] items = ingredient.ingredient().getItems();
            if (items.length > 0) {
                missing.add(items[0].copyWithCount(ingredient.count()));
            }
        }
        return new RecipeHints(List.copyOf(missing), recipe.results());
    }

    public ItemStack result(int index) {
        return index < results.size() ? results.get(index) : ItemStack.EMPTY;
    }
}
