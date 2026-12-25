package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.mekanism.InfuserLeftover;
import fr.thegostsniperfr.arffornia.compat.mekanism.MekanismCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;
import java.util.Map;

/** What other mods' first power machines do not say, on the item itself: a player reads it before placing the block. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class FirstPowerTips {
    private static final Map<String, List<String>> TIPS = Map.of(
            "mekanismgenerators:heat_generator", List.of("tooltip.arffornia.heat_generator.front", "tooltip.arffornia.heat_generator.lava", "tooltip.arffornia.heat_generator.safe"),
            "create:mechanical_mixer", List.of("tooltip.arffornia.mechanical_mixer.speed", "tooltip.arffornia.mechanical_mixer.gears", "tooltip.arffornia.basin.fill"),
            "create:mechanical_press", List.of("tooltip.arffornia.basin.fill"),
            "create:crushing_wheel", List.of("tooltip.arffornia.crushing_wheel.too_heavy", "tooltip.arffornia.crushing_wheel.own_wheel"),
            "create:basin", List.of("tooltip.arffornia.basin.fill"),
            "ae2:charged_certus_quartz_crystal", List.of("tooltip.arffornia.fluix.water", "tooltip.arffornia.fluix.step_back"),
            "ae2:fluix_crystal", List.of("tooltip.arffornia.fluix.water", "tooltip.arffornia.fluix.step_back"),
            "ae2:drive", List.of("tooltip.arffornia.first_network.nether", "tooltip.arffornia.first_network.diamonds"),
            "ae2:terminal", List.of("tooltip.arffornia.first_network.nether", "tooltip.arffornia.first_network.diamonds"));

    private static final boolean HAS_MEKANISM = ModList.get().isLoaded(MekanismCompat.MOD_ID);

    private FirstPowerTips() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        List<String> tips = TIPS.getOrDefault(BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem()).toString(), List.of());
        for (int line = 0; line < tips.size(); line++) {
            event.getToolTip().add(1 + line, Component.translatable(tips.get(line)).withStyle(ChatFormatting.GRAY));
        }
        if (HAS_MEKANISM && event.getEntity() != null) {
            event.getToolTip().addAll(1, InfuserLeftover.refusal(event.getEntity(), event.getItemStack()));
        }
    }
}
