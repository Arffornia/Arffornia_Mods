package fr.thegostsniperfr.arffornia.compat.grids;

import fr.thegostsniperfr.arffornia.mixin.compat.sophisticated.CraftingUpgradeContainerAccess;
import net.minecraft.server.level.ServerPlayer;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer;

final class SophisticatedGrids {
    private SophisticatedGrids() {
    }

    static void rematch(ServerPlayer player) {
        if (player.containerMenu instanceof StorageContainerMenuBase<?> menu) {
            menu.getUpgradeContainers().values().forEach(container -> {
                if (container instanceof CraftingUpgradeContainer crafting) {
                    ((CraftingUpgradeContainerAccess) crafting).arffornia$rematch(crafting.getCraftMatrix());
                }
            });
        }
    }
}
