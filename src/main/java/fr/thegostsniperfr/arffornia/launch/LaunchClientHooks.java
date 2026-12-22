package fr.thegostsniperfr.arffornia.launch;

import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket;

import java.util.function.Consumer;

/** The client shows live launches through this hook, set from the client entry point. */
public final class LaunchClientHooks {
    private static volatile Consumer<ClientboundLiveLaunchPacket> show = packet -> {
    };

    private LaunchClientHooks() {
    }

    public static void set(Consumer<ClientboundLiveLaunchPacket> handler) {
        show = handler;
    }

    public static void show(ClientboundLiveLaunchPacket packet) {
        show.accept(packet);
    }
}
