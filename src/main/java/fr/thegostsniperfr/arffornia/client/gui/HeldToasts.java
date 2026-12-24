package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ToastAddEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The game's own toasts and our screens. An advancement and the notice about unsigned chat wait until our screen or our
 * tutorial step leaves the corner they would cover. The game's first-steps lessons ("Move with W, A, S and D") never
 * show: the welcome card and the tour teach the same. "New recipes" is dropped there too, the recipe book marks them. Our toasts keep clear by themselves, see {@link ToastClearance}.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class HeldToasts {
    /** The welcome card opens within this time after joining. */
    private static final int WELCOME_TICKS = 100;
    private static final List<Toast> HELD = new ArrayList<>();

    private HeldToasts() {
    }

    @SubscribeEvent
    static void onToast(ToastAddEvent event) {
        if (event.getToast() instanceof TutorialToast || event.getToast() instanceof RecipeToast && isCornerTaken(Minecraft.getInstance())
                || isHeldBack(event.getToast()) && hold(event.getToast(), isCornerTaken(Minecraft.getInstance()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        release(isCornerTaken(mc)).forEach(mc.getToasts()::addToast);
    }

    private static boolean isHeldBack(Toast toast) {
        return toast instanceof AdvancementToast || toast instanceof SystemToast system && system.getToken() == SystemToast.SystemToastId.UNSECURE_SERVER_WARNING;
    }

    private static boolean isCornerTaken(Minecraft mc) {
        return mc.player == null || mc.player.tickCount < WELCOME_TICKS || TutorialHud.trackerArea() != null || mc.screen != null && isOurs(mc.screen.getClass());
    }

    static boolean isOurs(Class<?> screen) {
        return screen.getName().startsWith(Arffornia.class.getPackageName() + ".");
    }

    static boolean hold(Toast toast, boolean isCornerTaken) {
        return isCornerTaken && HELD.add(toast);
    }

    /** The toasts to show now, in the order they came. */
    static List<Toast> release(boolean isCornerTaken) {
        if (isCornerTaken || HELD.isEmpty()) {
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
