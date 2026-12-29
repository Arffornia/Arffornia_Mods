package fr.thegostsniperfr.arffornia.recipe.choice;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.recipes.Ae2RecipeParts;
import fr.thegostsniperfr.arffornia.compat.recipes.CreateRecipeParts;
import fr.thegostsniperfr.arffornia.compat.recipes.MekanismRecipeParts;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Reads what a recipe spends. A kind of recipe not known here, one that gives a second thing or gives by chance, or one
 * that asks for something the pack does not have is left out: nothing true can be said of what it saves.
 */
public final class RecipeReader {
    private RecipeReader() {
    }

    static Optional<RecipeWay> read(RecipeHolder<?> holder, RecipeManager recipes, HolderLookup.Provider registries) {
        try {
            int made = RecipeResults.of(holder, registries).getCount();
            return parts(holder.value(), recipes).map(RecipeReader::merged).filter(parts -> !parts.isEmpty())
                    .map(parts -> new RecipeWay(holder.id(), runBy(holder.value()), parts, made));
        } catch (RuntimeException | LinkageError e) {
            Arffornia.LOGGER.warn("Recipe {} throws when asked for its ingredients, passed over", holder.id(), e);
            return Optional.empty();
        }
    }

    private static ResourceLocation runBy(Recipe<?> recipe) {
        return recipe instanceof MachineRecipe machine ? machine.machine() : BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
    }

    private static Optional<List<RecipePart>> parts(Recipe<?> recipe, RecipeManager recipes) {
        if (recipe instanceof StagedCraftingRecipe staged) {
            return crafting(staged.inner());
        }
        if (recipe instanceof CraftingRecipe crafting) {
            return crafting(crafting);
        }
        if (recipe instanceof MachineRecipe machine) {
            return machine(machine);
        }
        ModList mods = ModList.get();
        if (mods.isLoaded("create") && CreateRecipeParts.reads(recipe)) {
            return CreateRecipeParts.of(recipe);
        }
        if (mods.isLoaded("ae2") && Ae2RecipeParts.reads(recipe)) {
            return Ae2RecipeParts.of(recipe);
        }
        if (mods.isLoaded("mekanism") && MekanismRecipeParts.reads(recipe)) {
            return MekanismRecipeParts.of(recipe, recipes);
        }
        return Optional.empty();
    }

    private static Optional<List<RecipePart>> crafting(CraftingRecipe recipe) {
        return recipe.isSpecial() ? Optional.empty()
                : allOf(recipe.getIngredients().stream().filter(ingredient -> ingredient != Ingredient.EMPTY)
                .map(ingredient -> items(ingredient, 1, isGivenBack(ingredient))).toList());
    }

    private static Optional<List<RecipePart>> machine(MachineRecipe recipe) {
        if (recipe.results().size() > 1 || !recipe.fluidResults().isEmpty()) {
            return Optional.empty();
        }
        List<Optional<RecipePart>> parts = new ArrayList<>();
        recipe.ingredients().forEach(sized -> parts.add(items(sized.ingredient(), sized.count(), false)));
        recipe.fluidIngredients().forEach(fluid -> parts.add(fluids(Arrays.asList(fluid.getFluids()), fluid.amount())));
        return allOf(parts);
    }

    private static boolean isGivenBack(Ingredient ingredient) {
        ItemStack[] stacks = ingredient.getItems();
        return stacks.length > 0 && Arrays.stream(stacks).allMatch(stack -> stack.getCraftingRemainingItem().is(stack.getItem()));
    }

    /** Empty when nothing loaded will do, as for a tag no mod fills. A tag is named after its vanilla item when it has one. */
    public static Optional<RecipePart> items(Ingredient ingredient, long amount, boolean isKept) {
        // NeoForge fills an empty tag with a barrier
        List<String> ids = Arrays.stream(ingredient.getItems()).filter(stack -> !stack.is(Items.BARRIER)).map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem())).distinct()
                .sorted(Comparator.comparing(id -> !id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE))).map(ResourceLocation::toString).toList();
        return ids.isEmpty() ? Optional.empty() : Optional.of(new RecipePart(false, ids, amount, isKept));
    }

    public static Optional<RecipePart> fluids(List<FluidStack> fluids, long amount) {
        List<String> ids = fluids.stream().map(fluid -> BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString()).distinct().toList();
        return ids.isEmpty() ? Optional.empty() : Optional.of(new RecipePart(true, ids, amount, false));
    }

    public static Optional<List<RecipePart>> allOf(List<Optional<RecipePart>> parts) {
        return parts.stream().anyMatch(Optional::isEmpty) ? Optional.empty() : Optional.of(parts.stream().map(Optional::orElseThrow).toList());
    }

    private static List<RecipePart> merged(List<RecipePart> parts) {
        List<RecipePart> merged = new ArrayList<>();
        for (RecipePart part : parts) {
            int same = -1;
            for (int i = 0; i < merged.size(); i++) {
                RecipePart known = merged.get(i);
                if (known.isFluid() == part.isFluid() && known.isKept() == part.isKept() && known.accepts().equals(part.accepts())) {
                    same = i;
                }
            }
            if (same < 0) {
                merged.add(part);
            } else {
                merged.set(same, part.withAmount(merged.get(same).amount() + part.amount()));
            }
        }
        return merged;
    }
}
