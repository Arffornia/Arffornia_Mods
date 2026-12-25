package fr.thegostsniperfr.arffornia.compat.mekanism;

import mekanism.api.chemical.ChemicalStack;
import mekanism.api.recipes.MekanismRecipeTypes;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Mekanism's infuser holds one infusion at a time and refuses any other without a word; its DUMP button, a picture without
 * a tooltip, empties it. Only called with Mekanism loaded.
 */
public final class InfuserLeftover {
    private InfuserLeftover() {
    }

    /** Why the infuser {@code player} has open refuses {@code stack}, and what to do; empty when it does not. */
    public static List<Component> refusal(Player player, ItemStack stack) {
        return player.containerMenu instanceof MekanismTileContainer<?> menu && menu.getTileEntity() instanceof TileEntityMetallurgicInfuser infuser
                ? refusal(player.level(), infuser, stack) : List.of();
    }

    static List<Component> refusal(Level level, TileEntityMetallurgicInfuser infuser, ItemStack stack) {
        ChemicalStack held = infuser.infusionTank.getStack();
        if (held.isEmpty() || !becomesAnother(level, held, stack)) {
            return List.of();
        }
        return List.of(Component.translatable("tooltip.arffornia.infuser.leftover", held.getTextComponent()).withStyle(ChatFormatting.YELLOW),
                Component.translatable("tooltip.arffornia.infuser.dump").withStyle(ChatFormatting.YELLOW));
    }

    private static boolean becomesAnother(Level level, ChemicalStack held, ItemStack stack) {
        return level.getRecipeManager().getAllRecipesFor(MekanismRecipeTypes.TYPE_CHEMICAL_CONVERSION.get()).stream()
                .filter(conversion -> conversion.value().test(stack)).findFirst()
                .filter(conversion -> !ChemicalStack.isSameChemical(held, conversion.value().getOutput(stack))).isPresent();
    }
}
