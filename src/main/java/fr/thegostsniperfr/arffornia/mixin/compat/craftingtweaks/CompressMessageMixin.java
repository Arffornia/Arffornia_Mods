package fr.thegostsniperfr.arffornia.mixin.compat.craftingtweaks;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import net.blay09.mods.craftingtweaks.network.CompressMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.RecipeCraftingHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import org.spongepowered.asm.mixin.Mixin;

/** Compress and decompress craft straight from the inventory; every one of them looks its recipe up here first. */
@Mixin(CompressMessage.class)
abstract class CompressMessageMixin {
    @WrapMethod(method = "assembleResult")
    private static ItemStack arffornia$withCraftingPlayer(CraftingInput input, RecipeCraftingHolder holder, ServerPlayer player,
                                                          Operation<ItemStack> original) {
        return CraftingPlayer.call(player, () -> original.call(input, holder, player));
    }
}
