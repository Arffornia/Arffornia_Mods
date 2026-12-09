package fr.thegostsniperfr.arffornia.compat.grids;

import appeng.menu.me.items.CraftingTermMenu;
import fr.thegostsniperfr.arffornia.mixin.compat.ae2.CraftingTermMenuAccess;
import net.minecraft.server.level.ServerPlayer;

final class Ae2Grids {
    private Ae2Grids() {
    }

    static void rematch(ServerPlayer player) {
        if (player.containerMenu instanceof CraftingTermMenu menu) {
            // Forced: the terminal skips a lookup when its grid has not changed.
            ((CraftingTermMenuAccess) menu).arffornia$updateOutput(true);
        }
    }
}
