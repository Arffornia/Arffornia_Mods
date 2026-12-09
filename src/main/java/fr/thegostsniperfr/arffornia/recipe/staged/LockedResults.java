package fr.thegostsniperfr.arffornia.recipe.staged;

import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

/**
 * The take-side guard of the milestone lock, for result slots filled without a player: Refined Storage's crafting grid
 * shares one result between every viewer, and any grid can show a result matched before access was lost. Refusing the
 * pickup leaves the grid and the result untouched, so nothing is lost or duplicated.
 */
public final class LockedResults {
    private LockedResults() {
    }

    /** False when only a staged recipe that refuses {@code player} makes {@code result} from {@code grid}. */
    public static boolean mayTake(Player player, @Nullable CraftingContainer grid, ItemStack result) {
        // A mod's result slot may have no crafting grid behind it: nothing to judge, and a throw here would kick the player.
        return grid == null || mayTake(player, grid.asCraftInput(), result);
    }

    public static boolean mayTake(Player player, CraftingInput input, ItemStack result) {
        if (!(player instanceof ServerPlayer) || player instanceof FakePlayer || result.isEmpty()) {
            return true;
        }
        return CraftingPlayer.call(player, () -> !onlyLockedRecipesMake(player.level(), input, result));
    }

    private static boolean onlyLockedRecipesMake(Level level, CraftingInput input, ItemStack result) {
        RecipeManager recipes = level.getRecipeManager();
        RegistryAccess access = level.registryAccess();
        boolean lockedMakesIt = false;
        for (RecipeHolder<CraftingRecipe> holder : recipes.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (holder.value() instanceof StagedCraftingRecipe staged && makes(staged, level, input, result) && !staged.matches(input, level)) {
                lockedMakesIt = true;
                break;
            }
        }
        return lockedMakesIt && recipes.getRecipesFor(RecipeType.CRAFTING, input, level).stream()
                .noneMatch(holder -> ItemStack.isSameItemSameComponents(holder.value().assemble(input, access), result));
    }

    private static boolean makes(StagedCraftingRecipe staged, Level level, CraftingInput input, ItemStack result) {
        ItemStack declared = staged.inner().getResultItem(level.registryAccess());
        return (declared.isEmpty() || declared.is(result.getItem())) && staged.inner().matches(input, level)
                && ItemStack.isSameItemSameComponents(staged.inner().assemble(input, level.registryAccess()), result);
    }
}
