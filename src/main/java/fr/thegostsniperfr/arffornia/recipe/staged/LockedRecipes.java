package fr.thegostsniperfr.arffornia.recipe.staged;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

import java.util.Optional;

public final class LockedRecipes {
    private LockedRecipes() {
    }

    public static Optional<RecipeHolder<CraftingRecipe>> craftingRecipeFor(Player player, CraftingInput input, Level level,
                                                                          Optional<RecipeHolder<CraftingRecipe>> found) {
        return found;
    }
}
