package fr.thegostsniperfr.arffornia.compat.grids;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.util.List;
import java.util.Optional;

/** Re-matches the open crafting grids of other mods that match for their player (AE2 crafting terminal, backpack crafting upgrade). */
public final class OtherModGrids {
    /** A crafting grid on screen and the slot that shows what it makes. */
    public record Grid(Slot result, int width, int height, List<ItemStack> items) {
    }

    private OtherModGrids() {
    }

    /** The grid of AE2's pattern terminal in crafting mode, the one other-mod grid that explains its lock on screen. */
    public static Optional<Grid> patternGrid(AbstractContainerMenu menu) {
        return ModList.get().isLoaded("ae2") ? Ae2Grids.patternGrid(menu) : Optional.empty();
    }

    public static void rematchOnClient(Player player) {
        if (ModList.get().isLoaded("ae2")) {
            Ae2Grids.rematchOnClient(player);
        }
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
