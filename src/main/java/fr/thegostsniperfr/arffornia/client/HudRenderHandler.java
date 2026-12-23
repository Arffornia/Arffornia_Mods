package fr.thegostsniperfr.arffornia.client;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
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
        if (mc.player != null && mc.screen == null && !mc.options.hideGui && !fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera.active()
                && !RocketClient.followsLaunch()) {
            GuiGraphics guiGraphics = event.getGuiGraphics();
            fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud.targetLine(guiGraphics, SyncedProgressionState.goal());
        }
    }
}