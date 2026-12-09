package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.slot.CraftingTermSlot;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * The AE2 crafting terminal shows its output for the menu's player, so a locked staged recipe shows nothing. The
 * client recomputes the output too, with no player: it hides a recipe the synced progression has not unlocked, since
 * the server's output stays empty and so sends nothing when the grid was filled server-side (JEI transfer, refills).
 */
@Mixin(CraftingTermMenu.class)
abstract class CraftingTermMenuMixin {
    @Shadow
    private RecipeHolder<CraftingRecipe> currentRecipe;

    @Shadow
    @Final
    private CraftingTermSlot outputSlot;

    @WrapMethod(method = "updateCurrentRecipeAndOutput")
    private void arffornia$withCraftingPlayer(boolean forceUpdate, Operation<Void> original) {
        Player player = ((CraftingTermMenu) (Object) this).getPlayer();
        CraftingPlayer.during(player, () -> original.call(forceUpdate));
        if (player.level().isClientSide() && StagedCraftingRecipe.hiddenOnClient(currentRecipe, SyncedProgressionState.get())) {
            currentRecipe = null;
            outputSlot.set(ItemStack.EMPTY);
        }
    }
}
