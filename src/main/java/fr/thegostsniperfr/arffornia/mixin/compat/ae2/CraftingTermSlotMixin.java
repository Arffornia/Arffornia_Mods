package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.helpers.InventoryAction;
import appeng.menu.slot.CraftingTermSlot;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

/**
 * AE2 crafts by looking the recipe up again when the output is clicked, before it takes anything from the grid or the
 * network: with the player set, a locked staged recipe is not found and the click crafts nothing.
 */
@Mixin(CraftingTermSlot.class)
abstract class CraftingTermSlotMixin {
    @WrapMethod(method = "doClick")
    private void arffornia$withCraftingPlayer(InventoryAction action, Player who, Operation<Void> original) {
        CraftingPlayer.during(who, () -> original.call(action, who));
    }
}
