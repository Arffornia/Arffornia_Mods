package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlock;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What the loaded recipes say of the machines: which can be had, and what to run in them first. */
public final class MachineWork {
    private MachineWork() {
    }

    /** Every item a crafting table or a machine of this mod makes. Reads all recipes, so keep the answer until they change. */
    public static Set<Item> made(RecipeManager recipes, HolderLookup.Provider registries) {
        Stream<ItemStack> crafted = recipes.getAllRecipesFor(RecipeType.CRAFTING).stream().map(holder -> holder.value().getResultItem(registries));
        return Stream.of(crafted, machined(recipes), recipes.getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()).stream().flatMap(holder -> holder.value().results().stream()))
                .flatMap(stacks -> stacks).filter(stack -> !stack.isEmpty()).map(ItemStack::getItem).collect(Collectors.toUnmodifiableSet());
    }

    private static Stream<ItemStack> machined(RecipeManager recipes) {
        return recipes.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().flatMap(holder -> holder.value().results().stream());
    }

    /** The machines whose controller passes {@code canHave}, in the same order. */
    public static List<MultiblockDefinition> listed(List<MultiblockDefinition> machines, Predicate<Item> canHave) {
        return machines.stream().filter(machine -> canHave.test(machine.trigger().asItem())).toList();
    }

    /** Whether the machine has anything to do with these recipes; the Settling Tank needs none. */
    public static boolean hasWork(RecipeManager recipes, MultiblockDefinition machine) {
        return machine.master() instanceof SettlingTankBlock
                || recipes.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().anyMatch(holder -> holder.value().machine().equals(machine.id()))
                || recipes.getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()).stream().anyMatch(holder -> isRunBy(holder.value(), machine));
    }

    /** The Injector runs every recipe of the ring, a detector those that end in it. */
    private static boolean isRunBy(AcceleratorRecipe recipe, MultiblockDefinition machine) {
        return machine.master() == ModBlocks.PARTICLE_INJECTOR.get() || recipe.detector().equals(BuiltInRegistries.BLOCK.getKey(machine.master()));
    }

    /** The recipe a player can try first: open to all, without liquids, from things no machine has to make, with the fewest ingredients. */
    public static Optional<MachineRecipe> first(RecipeManager recipes, MultiblockDefinition machine) {
        Set<Item> machined = machined(recipes).map(ItemStack::getItem).collect(Collectors.toSet());
        return recipes.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(machine.id()) && !holder.value().results().isEmpty())
                .filter(holder -> holder.value().ingredients().stream().allMatch(ingredient -> ingredient.getItems().length > 0))
                .min(Comparator.comparing((RecipeHolder<MachineRecipe> holder) -> holder.value().stage().isPresent())
                        .thenComparing(holder -> !holder.value().fluidIngredients().isEmpty() || !holder.value().fluidResults().isEmpty())
                        .thenComparing(holder -> holder.value().ingredients().stream().anyMatch(ingredient -> Stream.of(ingredient.getItems()).allMatch(stack -> machined.contains(stack.getItem()))))
                        .thenComparing(holder -> holder.value().ingredients().size())
                        .thenComparing(RecipeHolder::id))
                .map(RecipeHolder::value);
    }
}
