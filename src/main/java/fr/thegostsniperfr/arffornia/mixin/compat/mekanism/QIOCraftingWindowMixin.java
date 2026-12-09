package fr.thegostsniperfr.arffornia.mixin.compat.mekanism;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.thegostsniperfr.arffornia.recipe.staged.LockedRecipes;
import mekanism.common.content.qio.QIOCraftingWindow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A QIO crafting window (dashboard block or portable dashboard) matches its recipe with no player, once for everyone
 * looking at it. Mekanism already asks per player whether the recipe may be shown and taken ({@code canViewRecipe}: the
 * output's pickup and the hidden result on the client) and re-checks before using the ingredients
 * ({@code validateAndUnlockRecipe}: click, number key and shift-click craft-all). Both now refuse a locked staged
 * recipe, so the result is hidden, cannot be picked up, and the grid keeps its ingredients.
 */
@Mixin(QIOCraftingWindow.class)
abstract class QIOCraftingWindowMixin {
    @Shadow
    @Nullable
    private RecipeHolder<CraftingRecipe> lastRecipe;

    @ModifyReturnValue(method = "canViewRecipe", at = @At("RETURN"))
    private boolean arffornia$hideLockedRecipe(boolean visible, ServerPlayer player) {
        return visible && !LockedRecipes.refuses(player, lastRecipe);
    }

    @Inject(method = "validateAndUnlockRecipe", at = @At("HEAD"), cancellable = true)
    private void arffornia$refuseLockedCraft(@Nullable Level level, Player player, CraftingInput input, CallbackInfoReturnable<Boolean> result) {
        if (LockedRecipes.refuses(player, lastRecipe)) {
            result.setReturnValue(false);
        }
    }
}
