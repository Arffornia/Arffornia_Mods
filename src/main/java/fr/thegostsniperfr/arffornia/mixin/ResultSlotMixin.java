package fr.thegostsniperfr.arffornia.mixin;

import fr.thegostsniperfr.arffornia.recipe.staged.LockedResults;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Every crafting result slot that does not override {@code mayPickup} (vanilla, backpack upgrades, Refined Storage grids). */
@Mixin(ResultSlot.class)
abstract class ResultSlotMixin extends Slot {
    @Shadow
    @Final
    private CraftingContainer craftSlots;

    private ResultSlotMixin(Container container, int slot, int x, int y) {
        super(container, slot, x, y);
    }

    @Override
    public boolean mayPickup(Player player) {
        return super.mayPickup(player) && LockedResults.mayTake(player, craftSlots, getItem());
    }
}
