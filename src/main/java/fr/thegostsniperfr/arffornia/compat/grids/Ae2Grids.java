package fr.thegostsniperfr.arffornia.compat.grids;

import appeng.menu.SlotSemantics;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import fr.thegostsniperfr.arffornia.mixin.compat.ae2.CraftingTermMenuAccess;
import fr.thegostsniperfr.arffornia.mixin.compat.ae2.PatternEncodingTermMenuAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import java.util.Arrays;
import java.util.Optional;

final class Ae2Grids {
    private Ae2Grids() {
    }

    static void rematch(ServerPlayer player) {
        if (player.containerMenu instanceof CraftingTermMenu menu) {
            // Forced: the terminal skips a lookup when its grid has not changed.
            ((CraftingTermMenuAccess) menu).arffornia$updateOutput(true);
        }
    }

    /** The pattern terminal's output is worked out by the client alone: the server never sends it. */
    static void rematchOnClient(Player player) {
        if (player.containerMenu instanceof PatternEncodingTermMenu menu) {
            ((PatternEncodingTermMenuAccess) menu).arffornia$updateOutput();
        }
    }

    static Optional<OtherModGrids.Grid> patternGrid(AbstractContainerMenu menu) {
        if (!(menu instanceof PatternEncodingTermMenu terminal)) {
            return Optional.empty();
        }
        Slot result = terminal.getSlots(SlotSemantics.CRAFTING_RESULT).getFirst();
        return result.isActive()
                ? Optional.of(new OtherModGrids.Grid(result, 3, 3, Arrays.stream(terminal.getCraftingGridSlots()).map(Slot::getItem).toList()))
                : Optional.empty();
    }
}
