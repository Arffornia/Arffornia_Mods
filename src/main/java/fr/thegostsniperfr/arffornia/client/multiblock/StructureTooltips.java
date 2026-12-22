package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tells how to see a structure's plan on the items a player starts from: its controller and the Wrench. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StructureTooltips {
    private static final String JEI_USES_KEY = "key.jei.showUses";
    private static final Map<Block, Integer> LAYERS_BELOW = new HashMap<>();
    private static Collection<MultiblockDefinition> known = List.of();

    private StructureTooltips() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        List<Component> lines = event.getToolTip();
        if (event.getItemStack().is(ModItems.WRENCH.get())) {
            lines.add(Component.translatable("tooltip.arffornia.wrench.form").withStyle(ChatFormatting.GRAY));
        } else if (event.getItemStack().getItem() instanceof BlockItem item
                && MultiblockDefinitions.client().stream().anyMatch(definition -> definition.trigger() == item.getBlock())) {
            if (ModList.get().isLoaded("jei")) {
                lines.add(1, Component.translatable("tooltip.arffornia.controller.plan",
                        Component.keybind(JEI_USES_KEY).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
            }
            int below = layersBelow(item.getBlock());
            lines.add(ModList.get().isLoaded("jei") ? 2 : 1, (below > 0 ? Component.translatable("tooltip.arffornia.controller.place_raised", below)
                    : Component.translatable("tooltip.arffornia.controller.place")).withStyle(ChatFormatting.GRAY));
        }
    }

    /** How many layers of its structure stand under a controller: on the ground itself, they would be in it. */
    private static int layersBelow(Block controller) {
        Collection<MultiblockDefinition> definitions = MultiblockDefinitions.client();
        if (definitions != known) {
            known = definitions;
            LAYERS_BELOW.clear();
        }
        return LAYERS_BELOW.computeIfAbsent(controller, trigger -> known.stream().filter(definition -> definition.trigger() == trigger)
                .mapToInt(definition -> MultiblockPlan.of(definition).trigger().getY()).max().orElse(0));
    }
}
