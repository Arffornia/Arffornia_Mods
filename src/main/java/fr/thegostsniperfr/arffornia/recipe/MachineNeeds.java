package fr.thegostsniperfr.arffornia.recipe;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * What to put in a machine now, read from its recipes. Every icon and sentence that tells a player what a machine takes
 * comes from here: a text that names an ingredient by hand is wrong as soon as the recipes change.
 *
 * @param recipe  the recipe the player is helped with
 * @param missing its ingredients not in the machine yet, each with the count still to add; empty when all are in
 */
public record MachineNeeds(RecipeHolder<MachineRecipe> recipe, List<SizedIngredient> missing) {

    /**
     * The recipe of {@code machine} the player is most likely making. When the machine already holds enough for one, that
     * is the one it runs, whatever else lies in its slots; otherwise one that takes everything already in the machine,
     * unlocked before locked, then the one the player carries the most ingredients of.
     *
     * @param hasTank whether the machine has the tank a recipe with a fluid needs
     * @return empty when no recipe takes what the machine holds
     */
    public static Optional<MachineNeeds> of(Collection<RecipeHolder<MachineRecipe>> recipes, ResourceLocation machine, boolean hasTank,
                                            List<ItemStack> inMachine, List<ItemStack> carried, Predicate<MachineRecipe> isUnlocked) {
        List<RecipeHolder<MachineRecipe>> candidates = recipes.stream()
                .filter(holder -> holder.value().machine().equals(machine))
                .filter(holder -> hasTank || holder.value().fluidIngredients().isEmpty() && holder.value().fluidResults().isEmpty())
                .toList();
        Optional<MachineNeeds> running = candidates.stream().filter(holder -> holder.value().allocate(inMachine).isPresent())
                .min(Comparator.comparing((RecipeHolder<MachineRecipe> holder) -> !isUnlocked.test(holder.value())).thenComparing(MachineRecipe.SEARCH_ORDER))
                .map(holder -> new MachineNeeds(holder, List.of()));
        return running.or(() -> candidates.stream()
                .filter(holder -> inMachine.stream().allMatch(stack -> stack.isEmpty() || takes(holder.value(), stack)))
                .map(holder -> new MachineNeeds(holder, missing(holder.value().ingredients(), inMachine)))
                .min(Comparator.comparing((MachineNeeds needs) -> !isUnlocked.test(needs.recipe.value()))
                        .thenComparing(needs -> !missing(needs.missing, carried).isEmpty())
                        .thenComparing(needs -> -covered(needs.missing, carried))
                        .thenComparing(needs -> needs.recipe.id())));
    }

    private static boolean takes(MachineRecipe recipe, ItemStack stack) {
        return recipe.ingredients().stream().anyMatch(ingredient -> ingredient.ingredient().test(stack));
    }

    private static long covered(List<SizedIngredient> wanted, List<ItemStack> carried) {
        return wanted.stream().filter(ingredient -> carried.stream().anyMatch(ingredient.ingredient()::test)).count();
    }

    private static List<SizedIngredient> missing(List<SizedIngredient> wanted, List<ItemStack> held) {
        int[] left = held.stream().mapToInt(ItemStack::getCount).toArray();
        List<SizedIngredient> missing = new ArrayList<>();
        for (SizedIngredient ingredient : wanted) {
            int needed = ingredient.count();
            for (int slot = 0; slot < left.length && needed > 0; slot++) {
                if (left[slot] > 0 && ingredient.ingredient().test(held.get(slot))) {
                    int take = Math.min(needed, left[slot]);
                    left[slot] -= take;
                    needed -= take;
                }
            }
            if (needed > 0) {
                missing.add(new SizedIngredient(ingredient.ingredient(), needed));
            }
        }
        return missing;
    }

    /** One item to show per missing ingredient, with its count: the one the player carries when a tag allows several. */
    public List<ItemStack> shown(List<ItemStack> carried) {
        return missing.stream().map(ingredient -> carried.stream().filter(ingredient.ingredient()::test).findFirst()
                .or(() -> Arrays.stream(ingredient.getItems()).findFirst())
                .map(stack -> stack.copyWithCount(ingredient.count())).orElse(ItemStack.EMPTY)).filter(stack -> !stack.isEmpty()).toList();
    }

    /** "2 × Iron Ingot, 1 × Charcoal". */
    public static Component names(List<ItemStack> stacks) {
        return ComponentUtils.formatList(stacks.stream()
                .map(stack -> Component.translatable("gui.arffornia.machine.need", stack.getCount(), stack.getHoverName())).toList(), ComponentUtils.DEFAULT_NO_STYLE_SEPARATOR);
    }
}
