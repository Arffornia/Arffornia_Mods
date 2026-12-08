package fr.thegostsniperfr.arffornia.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/** The crafting table and the inventory grid both match their recipe here: staged recipes learn who is crafting. */
@Mixin(CraftingMenu.class)
abstract class CraftingMenuMixin {
    @WrapMethod(method = "slotChangedCraftingGrid")
    private static void arffornia$withCraftingPlayer(AbstractContainerMenu menu, Level level, Player player,
                                                     CraftingContainer craftSlots, ResultContainer resultSlots,
                                                     @Nullable RecipeHolder<CraftingRecipe> recipe, Operation<Void> original) {
        CraftingPlayer.during(player, () -> original.call(menu, level, player, craftSlots, resultSlots, recipe));
    }
}
