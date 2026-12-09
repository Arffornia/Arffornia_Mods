package fr.thegostsniperfr.arffornia.compat.integratedterminals;

import net.minecraft.server.level.ServerPlayer;
import org.cyclops.integratedterminals.api.terminalstorage.ITerminalStorageTabCommon;
import org.cyclops.integratedterminals.core.terminalstorage.TerminalStorageTabIngredientComponentItemStackCraftingCommon;
import org.cyclops.integratedterminals.inventory.container.ContainerTerminalStorageBase;

/**
 * Re-matches the crafting tab of an open Integrated Terminal. Its result container marks the tab dirty, which looks the
 * recipe up again for the player. Mekanism's QIO windows need nothing here: they ask per player on every sync.
 */
public final class TerminalCraftingGrids {
    private TerminalCraftingGrids() {
    }

    public static void rematch(ServerPlayer player) {
        if (!(player.containerMenu instanceof ContainerTerminalStorageBase<?> terminal)) {
            return;
        }
        for (ITerminalStorageTabCommon tab : terminal.getTabsCommon().values()) {
            if (tab instanceof TerminalStorageTabIngredientComponentItemStackCraftingCommon crafting && crafting.getInventoryCraftResult() != null) {
                crafting.getInventoryCraftResult().setChanged();
            }
        }
        terminal.broadcastChanges();
    }
}
