package fr.thegostsniperfr.arffornia.client;

import net.minecraft.network.chat.Component;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public class HudRenderHandler {
    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && !mc.options.hideGui && !fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera.active()) {
            GuiGraphics guiGraphics = event.getGuiGraphics();
            Component textToDisplay = Component.translatable("hud.arffornia.target", ClientProgressionData.currentMilestoneTarget);

            fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud.targetLine(guiGraphics, textToDisplay);
        }
    }
}