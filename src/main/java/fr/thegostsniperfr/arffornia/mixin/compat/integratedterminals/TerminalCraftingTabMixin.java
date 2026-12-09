package fr.thegostsniperfr.arffornia.mixin.compat.integratedterminals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import fr.thegostsniperfr.arffornia.recipe.staged.LockedRecipes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.cyclops.integratedterminals.core.terminalstorage.TerminalStorageTabIngredientComponentItemStackCraftingCommon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

/**
 * The Integrated Terminals crafting tab looks its recipe up through Cyclops Core's cache, shared by every player and
 * filled with no player, so a staged recipe always matches there. The cached answer is kept for the cache's sake and
 * checked here against the terminal's player.
 */
@Mixin(TerminalStorageTabIngredientComponentItemStackCraftingCommon.class)
abstract class TerminalCraftingTabMixin {
    @WrapOperation(method = "updateCraftingResult", at = @At(value = "INVOKE",
            target = "Lorg/cyclops/cyclopscore/helper/CraftingHelpers;findRecipeCached(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Z)Ljava/util/Optional;"))
    @SuppressWarnings("unchecked")
    private Optional<?> arffornia$recipeForThePlayer(RecipeType<?> type, RecipeInput input, Level level, boolean uniqueInventory,
                                                     Operation<Optional<?>> original, @Local(argsOnly = true) Player player) {
        Optional<?> found = original.call(type, input, level, uniqueInventory);
        if (type != RecipeType.CRAFTING || !(input instanceof CraftingInput craftingInput)) {
            return found;
        }
        return LockedRecipes.craftingRecipeFor(player, craftingInput, level, (Optional<RecipeHolder<CraftingRecipe>>) found);
    }
}
