package fr.thegostsniperfr.arffornia.recipe.staged;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;

public final class CraftingGrids {
    private CraftingGrids() {
    }

    /** A grid keeps the output it was matched with until something re-matches it: do so whenever the player's progression or its state changes. */
    public static void rematch(ServerPlayer player) {
        if (player.containerMenu instanceof CraftingMenu || player.containerMenu instanceof InventoryMenu) {
            player.containerMenu.slotsChanged(player.getInventory());
        }
    }
}
