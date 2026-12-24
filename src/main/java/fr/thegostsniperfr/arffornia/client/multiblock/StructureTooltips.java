package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PortMouth;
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

/** Tells how to see a structure's plan on the items a player starts from, its controller and the Wrench, and by which side a port works. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StructureTooltips {
    private static final String JEI_USES_KEY = "key.jei.showUses";
    /** Replaced whole, never changed: the game also builds tooltips on a background thread, for the recipe book's search. */
    private static volatile Known known = new Known(List.of(), Map.of());

    /** @param placing how to place each controller, for these definitions */
    private record Known(Collection<MultiblockDefinition> definitions, Map<Block, Component> placing) {
    }

    private StructureTooltips() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        List<Component> lines = event.getToolTip();
        if (event.getItemStack().is(ModItems.WRENCH.get())) {
            lines.add(Component.translatable("tooltip.arffornia.wrench.form").withStyle(ChatFormatting.GRAY));
        } else if (event.getItemStack().getItem() instanceof BlockItem item && item.getBlock() instanceof PortMouth) {
            lines.add(1, Component.translatable("tooltip.arffornia.port.mouth").withStyle(ChatFormatting.GRAY));
            lines.add(2, Component.translatable("tooltip.arffornia.port.wrench").withStyle(ChatFormatting.GRAY));
        } else if (event.getItemStack().getItem() instanceof BlockItem item && placing().containsKey(item.getBlock())) {
            if (ModList.get().isLoaded("jei")) {
                lines.add(1, Component.translatable("tooltip.arffornia.controller.plan",
                        Component.keybind(JEI_USES_KEY).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
            }
            lines.add(ModList.get().isLoaded("jei") ? 2 : 1, placing().get(item.getBlock()));
        }
    }

    private static Map<Block, Component> placing() {
        Collection<MultiblockDefinition> definitions = MultiblockDefinitions.client();
        Known current = known;
        if (current.definitions() != definitions) {
            Map<Block, Component> placing = new HashMap<>();
            for (MultiblockDefinition definition : definitions) {
                try {
                    placing.put(definition.trigger(), placing(MultiblockPlan.of(definition)));
                } catch (RuntimeException e) {
                    Arffornia.LOGGER.error("No tooltip for the controller of {}: the server sent a definition that has no plan", definition.id(), e);
                }
            }
            current = new Known(definitions, Map.copyOf(placing));
            known = current;
        }
        return current.placing();
    }

    /** Placed on the ground, a controller of an upper layer would have the layers below it in the ground. */
    private static Component placing(MultiblockPlan plan) {
        int below = plan.trigger().getY();
        return plan.support().map(support -> Component.translatable("tooltip.arffornia.controller.place_on", support.getName()))
                .orElseGet(() -> below == 0 ? Component.translatable("tooltip.arffornia.controller.place")
                        : Component.translatable("tooltip.arffornia.controller.place_raised", below)).withStyle(ChatFormatting.GRAY);
    }
}
