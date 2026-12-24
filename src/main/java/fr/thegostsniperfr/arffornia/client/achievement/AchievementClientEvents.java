package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ServerboundOpenAchievementsPacket;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The toast queue's clock, and the Achievements button of the pause screen (spec 024: no new key). */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class AchievementClientEvents {
    private AchievementClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        AchievementToasts.tick();
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof PauseScreen pause) || !pause.showsPauseMenu() || Minecraft.getInstance().getConnection() == null) {
            return;
        }
        if (!Minecraft.getInstance().getConnection().hasChannel(ServerboundOpenAchievementsPacket.TYPE)) {
            return;
        }
        event.addListener(Button.builder(Component.translatable("gui.arffornia.achievements.button"),
                        button -> PacketDistributor.sendToServer(new ServerboundOpenAchievementsPacket()))
                .bounds(6, event.getScreen().height - 26, 110, 20).build());
        event.addListener(Button.builder(Component.translatable("gui.arffornia.paths.button"), button -> {
                    // The answer waits behind any open screen.
                    Minecraft.getInstance().setScreen(null);
                    TutorialClient.request(Request.PATHS, "");
                })
                .bounds(120, event.getScreen().height - 26, 90, 20).build());
    }
}
