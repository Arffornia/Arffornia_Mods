package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The tutorial engine's lifecycle: data pack reload, ticks, login, logout and server stop. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TutorialEvents {
    private TutorialEvents() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new TutorialLoader());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Tutorials.tick(event.getServer());
        TutorialBot.tick(event.getServer());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Tutorials.onLogin(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Tutorials.onLogout(player);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        Tutorials.onServerStopping(event.getServer());
    }
}
