package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** Restart is destructive (GUI-28): it names the tutorial and what is lost, and Cancel brings the player back. */
final class RestartConfirm {
    private RestartConfirm() {
    }

    static void open(@Nullable Screen back, Component tutorial, boolean inPlot) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                TutorialClient.request(Request.RESTART, "");
                mc.setScreen(null);
            } else {
                mc.setScreen(back);
            }
        }, Component.translatable("gui.arffornia.tutorial.restart.title", tutorial),
                Component.translatable(inPlot ? "gui.arffornia.tutorial.restart.plot" : "gui.arffornia.tutorial.restart.world"),
                Component.translatable("gui.arffornia.tutorial.restart.confirm"), CommonComponents.GUI_CANCEL));
    }
}
