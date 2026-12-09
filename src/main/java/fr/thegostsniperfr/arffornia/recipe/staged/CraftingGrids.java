package fr.thegostsniperfr.arffornia.recipe.staged;

import fr.thegostsniperfr.arffornia.compat.grids.OtherModGrids;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingMenu;

public final class CraftingGrids {
    private CraftingGrids() {
    }

    /** A grid keeps the output it was matched with until something re-matches it: do so whenever the player's progression or its state changes. */
    public static void rematch(ServerPlayer player) {
        // The 2x2 grid keeps its contents and result behind any other open menu, and accepts clicks again once it closes.
        player.inventoryMenu.slotsChanged(player.getInventory());
        if (player.containerMenu instanceof CraftingMenu) {
            player.containerMenu.slotsChanged(player.getInventory());
        }
        OtherModGrids.rematch(player);
    }
}
