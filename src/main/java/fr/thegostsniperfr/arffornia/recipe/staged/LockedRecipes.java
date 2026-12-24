package fr.thegostsniperfr.arffornia.recipe.staged;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The milestone lock for grids that match their recipe without a player and keep the answer: a Mekanism QIO window is
 * shared by everyone at the dashboard, Integrated Terminals caches its lookup per grid for all players. They ask here,
 * for the player in front of the grid, before showing or crafting. Fake players pass (decision G1).
 */
public final class LockedRecipes {
    private LockedRecipes() {
    }

    public static boolean refuses(Player player, @Nullable RecipeHolder<?> recipe) {
        if (recipe == null || !(recipe.value() instanceof StagedCraftingRecipe staged)) {
            return false;
        }
        AtomicBoolean allowed = new AtomicBoolean(true);
        CraftingPlayer.during(player, () -> allowed.set(StagedCraftingRecipe.allowsCurrentCrafter(staged.gate())));
        return !allowed.get();
    }

    /** The staged recipe {@code input} makes, when {@code player}'s team has not unlocked it. */
    public static Optional<StagedCraftingRecipe> lockedFor(Player player, CraftingInput input, Level level) {
        for (RecipeHolder<CraftingRecipe> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (holder.value() instanceof StagedCraftingRecipe staged && staged.inner().matches(input, level) && refuses(player, holder)) {
                return Optional.of(staged);
            }
        }
        return Optional.empty();
    }

    /** {@code found} unless it refuses {@code player}; then what the grid gives that player, as the crafting table would. */
    public static Optional<RecipeHolder<CraftingRecipe>> craftingRecipeFor(Player player, CraftingInput input, Level level,
                                                                          Optional<RecipeHolder<CraftingRecipe>> found) {
        if (found.isEmpty() || !refuses(player, found.get())) {
            return found;
        }
        AtomicReference<Optional<RecipeHolder<CraftingRecipe>>> forPlayer = new AtomicReference<>(Optional.empty());
        CraftingPlayer.during(player, () -> forPlayer.set(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)));
        return forPlayer.get();
    }
}
