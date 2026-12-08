package fr.thegostsniperfr.arffornia.recipe.staged;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;

public final class CraftingGrids {
    private CraftingGrids() {
    }

    /** A grid matched while its recipe was locked keeps an empty output until something re-matches it: do so when the team gains a milestone. */
    public static void rematch(ServerPlayer player) {
        if (player.containerMenu instanceof CraftingMenu || player.containerMenu instanceof InventoryMenu) {
            player.containerMenu.slotsChanged(player.getInventory());
        }
    }
}
