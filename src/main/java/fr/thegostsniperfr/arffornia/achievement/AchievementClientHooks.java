package fr.thegostsniperfr.arffornia.achievement;

import fr.thegostsniperfr.arffornia.network.ClientboundAchievementFireworkPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementsScreenPacket;

import java.util.function.Consumer;

/** The client shows toasts, fireworks and the screen through these hooks, set from the client entry point. */
public final class AchievementClientHooks {
    private static volatile Consumer<ClientboundAchievementToastPacket> toast = packet -> {
    };
    private static volatile Consumer<ClientboundAchievementFireworkPacket> firework = packet -> {
    };
    private static volatile Consumer<ClientboundAchievementsScreenPacket> screen = packet -> {
    };

    private AchievementClientHooks() {
    }

    public static void set(Consumer<ClientboundAchievementToastPacket> toastHandler, Consumer<ClientboundAchievementFireworkPacket> fireworkHandler,
                           Consumer<ClientboundAchievementsScreenPacket> screenHandler) {
        toast = toastHandler;
        firework = fireworkHandler;
        screen = screenHandler;
    }

    public static void toast(ClientboundAchievementToastPacket packet) {
        toast.accept(packet);
    }

    public static void firework(ClientboundAchievementFireworkPacket packet) {
        firework.accept(packet);
    }

    public static void screen(ClientboundAchievementsScreenPacket packet) {
        screen.accept(packet);
    }
}
