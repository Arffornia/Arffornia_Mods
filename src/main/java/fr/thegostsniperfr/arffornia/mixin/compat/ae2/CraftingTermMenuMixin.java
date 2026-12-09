package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.menu.me.items.CraftingTermMenu;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import org.spongepowered.asm.mixin.Mixin;

/** The AE2 crafting terminal shows its output for the menu's player, so a locked staged recipe shows nothing. */
@Mixin(CraftingTermMenu.class)
abstract class CraftingTermMenuMixin {
    @WrapMethod(method = "updateCurrentRecipeAndOutput")
    private void arffornia$withCraftingPlayer(boolean forceUpdate, Operation<Void> original) {
        CraftingPlayer.during(((CraftingTermMenu) (Object) this).getPlayer(), () -> original.call(forceUpdate));
    }
}
