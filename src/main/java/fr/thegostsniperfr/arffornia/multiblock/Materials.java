package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

/** What to gather to craft the blocks a player still lacks for a machine. */
public final class Materials {
    private static final int GRID = 3;

    private Materials() {
    }

    /**
     * One craft of a part.
     *
     * @param made  how many it gives
     * @param parts for each filled cell of the grid, what may lie there
     */
    public record Craft<T>(int made, List<List<T>> parts) {
    }

    /**
     * The materials of the blocks of {@code wanted} the player has not got, for whole crafts. The plan's blocks and this mod's are
     * taken apart; anything else (a hopper, a furnace) is a material, since players know how to get it.
     *
     * @param stock   how many of an item the player has
     * @param recipes how a block is crafted
     */
    public static Map<Item, Integer> of(MachineSheet sheet, Map<Block, Integer> wanted, ToIntFunction<Item> stock, Function<Block, Optional<CraftingRecipe>> recipes,
                                        HolderLookup.Provider registries) {
        Set<Block> planned = sheet.plan().counts().keySet();
        Map<Item, Integer> items = new LinkedHashMap<>();
        wanted.forEach((block, count) -> items.merge(block.asItem(), count, Integer::sum));
        return toGather(items, stock, item -> item instanceof BlockItem placed && (planned.contains(placed.getBlock()) || isOurs(placed.getBlock()))
                ? recipes.apply(placed.getBlock()).map(recipe -> craft(recipe, registries)) : Optional.empty());
    }

    private static boolean isOurs(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Arffornia.MODID);
    }

    private static Craft<Item> craft(CraftingRecipe recipe, HolderLookup.Provider registries) {
        return new Craft<>(recipe.getResultItem(registries).getCount(), recipe.getIngredients().stream()
                .map(ingredient -> Stream.of(ingredient.getItems()).map(stack -> stack.getItem()).toList()).filter(items -> !items.isEmpty()).toList());
    }

    /** The crafting recipe named after the block if there is one, since that is the one this mod or the game gives it. */
    public static Optional<CraftingRecipe> recipe(RecipeManager recipes, HolderLookup.Provider registries, Block block) {
        return recipes.getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> RecipeResults.of(holder, registries).is(block.asItem()) && !holder.value().getIngredients().isEmpty()
                        && holder.value().canCraftInDimensions(GRID, GRID))
                .min(Comparator.comparing((RecipeHolder<CraftingRecipe> holder) -> !holder.id().equals(BuiltInRegistries.BLOCK.getKey(block))).thenComparing(RecipeHolder::id))
                .map(RecipeHolder::value);
    }

    /**
     * @param crafts how to make an item; empty for a material
     * @return how many of each material the crafts take, whatever the player already has of it, the most numerous first
     */
    public static <T> Map<T, Integer> toGather(Map<T, Integer> wanted, ToIntFunction<T> stock, Function<T, Optional<Craft<T>>> crafts) {
        Map<T, Integer> needed = new LinkedHashMap<>();
        Map<T, Integer> spare = new HashMap<>();
        wanted.forEach((item, count) -> take(item, count, stock, crafts, spare, new HashSet<>(), needed));
        Map<T, Integer> sorted = new LinkedHashMap<>();
        needed.entrySet().stream().sorted(Map.Entry.<T, Integer>comparingByValue().reversed()).forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }

    /** Uses what is spare, then crafts the rest and keeps what a craft gives too many of for the next need. */
    private static <T> void take(T item, int count, ToIntFunction<T> stock, Function<T, Optional<Craft<T>>> crafts, Map<T, Integer> spare, Set<T> path, Map<T, Integer> needed) {
        // a recipe pack may make two blocks from each other
        Optional<Craft<T>> craft = path.contains(item) ? Optional.empty() : crafts.apply(item).filter(found -> found.made() > 0 && !found.parts().isEmpty());
        if (craft.isEmpty()) {
            needed.merge(item, count, Integer::sum);
            return;
        }
        int have = spare.computeIfAbsent(item, stock::applyAsInt);
        int used = Math.min(have, count);
        int times = Math.ceilDiv(count - used, craft.get().made());
        spare.put(item, have - used + times * craft.get().made() - (count - used));
        if (times == 0) {
            return;
        }
        Map<T, Integer> parts = new LinkedHashMap<>();
        craft.get().parts().forEach(options -> parts.merge(options.stream().max(Comparator.comparingInt(stock)).orElseThrow(), times, Integer::sum));
        path.add(item);
        parts.forEach((part, needs) -> take(part, needs, stock, crafts, spare, path, needed));
        path.remove(item);
    }
}
