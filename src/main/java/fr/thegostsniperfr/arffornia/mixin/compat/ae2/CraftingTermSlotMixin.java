package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.api.inventories.InternalInventory;
import appeng.helpers.InventoryAction;
import appeng.menu.slot.CraftingTermSlot;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import fr.thegostsniperfr.arffornia.recipe.staged.LockedResults;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.ArrayList;
import java.util.List;

/**
 * AE2 crafts by looking the recipe up again when the output is clicked, before it takes anything from the grid or the
 * network: with the player set, a locked staged recipe is not found and the click crafts nothing. A stale locked output
 * is refused up front, so "craft all" does not run its whole loop for nothing.
 */
@Mixin(CraftingTermSlot.class)
abstract class CraftingTermSlotMixin {
    @Shadow
    @Final
    private InternalInventory pattern;

    @WrapMethod(method = "doClick")
    private void arffornia$withCraftingPlayer(InventoryAction action, Player who, Operation<Void> original) {
        List<ItemStack> grid = new ArrayList<>(9);
        for (int slot = 0; slot < 9; slot++) {
            grid.add(pattern.getStackInSlot(slot));
        }
        if (!LockedResults.mayTake(who, CraftingInput.of(3, 3, grid), ((CraftingTermSlot) (Object) this).getItem())) {
            return;
        }
        CraftingPlayer.during(who, () -> original.call(action, who));
    }
}
