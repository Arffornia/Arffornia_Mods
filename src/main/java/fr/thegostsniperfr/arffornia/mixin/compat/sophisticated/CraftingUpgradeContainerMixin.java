package fr.thegostsniperfr.arffornia.mixin.compat.sophisticated;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.ArrayList;
import java.util.List;

/**
 * The backpack crafting upgrade matches its grid for the backpack's player, so a locked staged recipe shows nothing.
 * When nothing matches, the upgrade keeps its last recipe and result list, and its "next result" buttons would put a
 * locked result back on display: they are cleared.
 */
@Mixin(CraftingUpgradeContainer.class)
abstract class CraftingUpgradeContainerMixin {
    @Shadow
    @Nullable
    private RecipeHolder<CraftingRecipe> lastRecipe;

    @Shadow
    private List<RecipeHolder<CraftingRecipe>> matchedCraftingRecipes;

    @Shadow
    @Final
    private List<ItemStack> matchedCraftingResults;

    @WrapMethod(method = "updateCraftingResult")
    private void arffornia$withCraftingPlayer(Level level, Player player, CraftingContainer grid, ResultContainer result, ResultSlot resultSlot,
                                              Operation<Void> original) {
        CraftingPlayer.during(player, () -> original.call(level, player, grid, result, resultSlot));
        if (!level.isClientSide() && resultSlot.getItem().isEmpty()) {
            lastRecipe = null;
            matchedCraftingRecipes = new ArrayList<>();
            matchedCraftingResults.clear();
        }
    }
}
