package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What the loaded recipes say of the machines: which can be had, and what to run in them first. */
public final class MachineWork {
    private MachineWork() {
    }

    /** The machines worth building here, in the same order: a recipe makes the controller, and the machine has something to do. Reads all recipes, so keep the answer until they change. */
    public static List<MultiblockDefinition> useful(List<MultiblockDefinition> machines, RecipeManager recipes, HolderLookup.Provider registries) {
        Set<Item> made = made(recipes, registries);
        return machines.stream().filter(machine -> made.contains(machine.trigger().asItem()) && hasWork(recipes, machine)).toList();
    }

    /** Every item a crafting table or a machine of this mod makes. */
    private static Set<Item> made(RecipeManager recipes, HolderLookup.Provider registries) {
        Stream<ItemStack> crafted = recipes.getAllRecipesFor(RecipeType.CRAFTING).stream().map(holder -> RecipeResults.of(holder, registries));
        return Stream.of(crafted, machined(recipes), recipes.getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()).stream().flatMap(holder -> holder.value().results().stream()))
                .flatMap(stacks -> stacks).filter(stack -> !stack.isEmpty()).map(ItemStack::getItem).collect(Collectors.toUnmodifiableSet());
    }

    private static Stream<ItemStack> machined(RecipeManager recipes) {
        return recipes.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().flatMap(holder -> holder.value().results().stream());
    }

    /** Whether the machine has anything to do with these recipes. */
    public static boolean hasWork(RecipeManager recipes, MultiblockDefinition machine) {
        return machine.master() instanceof MultiblockMasterBlock master && master.worksWithoutRecipes()
                || recipes.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().anyMatch(holder -> holder.value().machine().equals(machine.id()))
                || recipes.getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()).stream().anyMatch(holder -> isRunBy(holder.value(), machine));
    }

    /** The Injector runs every recipe of the ring, a detector those that end in it. */
    private static boolean isRunBy(AcceleratorRecipe recipe, MultiblockDefinition machine) {
        return machine.master() == ModBlocks.PARTICLE_INJECTOR.get() || recipe.detector().equals(BuiltInRegistries.BLOCK.getKey(machine.master()));
    }

    /** The recipe a player can try first: open to all, without liquids, from vanilla items, with the fewest ingredients. */
    public static Optional<MachineRecipe> first(RecipeManager recipes, MultiblockDefinition machine) {
        return recipes.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(machine.id()) && !holder.value().results().isEmpty())
                .filter(holder -> holder.value().ingredients().stream().noneMatch(ingredient -> ingredient.ingredient().hasNoItems()))
                .min(Comparator.comparing((RecipeHolder<MachineRecipe> holder) -> holder.value().stage().isPresent())
                        .thenComparing(holder -> !holder.value().fluidIngredients().isEmpty() || !holder.value().fluidResults().isEmpty())
                        .thenComparing(holder -> !holder.value().ingredients().stream().allMatch(ingredient -> isVanilla(known(ingredient.getItems()))))
                        .thenComparing(holder -> holder.value().ingredients().size())
                        .thenComparing(RecipeHolder::id))
                .map(RecipeHolder::value);
    }

    /** Of the items that will do, the one a player is most likely to know: vanilla's if there is one. */
    public static ItemStack known(ItemStack[] items) {
        return Stream.of(items).filter(MachineWork::isVanilla).findFirst().orElse(items[0]);
    }

    private static boolean isVanilla(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE);
    }
}
