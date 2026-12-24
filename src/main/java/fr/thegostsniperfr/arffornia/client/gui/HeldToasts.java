package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.screen.SpaceElevatorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ToastAddEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The game's own advancement toasts wait while the launch post is open: choosing a goal hands out items, and the toast
 * they earn would cover the buttons. Ours keep clear by themselves, see {@link ToastClearance}.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class HeldToasts {
    private static final List<Toast> HELD = new ArrayList<>();

    private HeldToasts() {
    }

    @SubscribeEvent
    static void onToast(ToastAddEvent event) {
        if (event.getToast() instanceof AdvancementToast && hold(event.getToast(), Minecraft.getInstance().screen instanceof SpaceElevatorScreen)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        release(mc.screen instanceof SpaceElevatorScreen).forEach(mc.getToasts()::addToast);
    }

    static boolean hold(Toast toast, boolean isPostOpen) {
        return isPostOpen && HELD.add(toast);
    }

    /** The toasts to show now, in the order they came. */
    static List<Toast> release(boolean isPostOpen) {
        if (isPostOpen || HELD.isEmpty()) {
            return List.of();
        }
        List<Toast> waiting = List.copyOf(HELD);
        HELD.clear();
        return waiting;
    }

    @SubscribeEvent
    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        HELD.clear();
    }
}
