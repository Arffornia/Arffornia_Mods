package fr.thegostsniperfr.arffornia.compat.grids;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/** Re-matches the open crafting grids of other mods that match for their player (AE2 crafting terminal, backpack crafting upgrade). */
public final class OtherModGrids {
    private OtherModGrids() {
    }

    public static void rematch(ServerPlayer player) {
        if (ModList.get().isLoaded("ae2")) {
            Ae2Grids.rematch(player);
        }
        if (ModList.get().isLoaded("sophisticatedcore")) {
            SophisticatedGrids.rematch(player);
        }
    }
}
