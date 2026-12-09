package fr.thegostsniperfr.arffornia.mixin.compat.sophisticated;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.level.Level;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer;
import org.spongepowered.asm.mixin.Mixin;

/** The backpack crafting upgrade matches its grid for the backpack's player, so a locked staged recipe shows nothing. */
@Mixin(CraftingUpgradeContainer.class)
abstract class CraftingUpgradeContainerMixin {
    @WrapMethod(method = "updateCraftingResult")
    private void arffornia$withCraftingPlayer(Level level, Player player, CraftingContainer grid, ResultContainer result, ResultSlot resultSlot,
                                              Operation<Void> original) {
        CraftingPlayer.during(player, () -> original.call(level, player, grid, result, resultSlot));
    }
}
