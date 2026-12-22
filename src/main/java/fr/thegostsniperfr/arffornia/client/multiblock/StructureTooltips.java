package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Tells how to see a structure's plan on the items a player starts from: its controller and the Wrench. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StructureTooltips {
    private static final String JEI_USES_KEY = "key.jei.showUses";

    private StructureTooltips() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().is(ModItems.WRENCH.get())) {
            event.getToolTip().add(Component.translatable("tooltip.arffornia.wrench.form").withStyle(ChatFormatting.GRAY));
        } else if (event.getItemStack().getItem() instanceof BlockItem item
                && MultiblockDefinitions.client().stream().anyMatch(definition -> definition.trigger() == item.getBlock())) {
            if (ModList.get().isLoaded("jei")) {
                event.getToolTip().add(Component.translatable("tooltip.arffornia.controller.plan",
                        Component.keybind(JEI_USES_KEY).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
            }
            event.getToolTip().add(Component.translatable("tooltip.arffornia.controller.place").withStyle(ChatFormatting.GRAY));
        }
    }
}
