package fr.thegostsniperfr.arffornia.station;

import fr.thegostsniperfr.arffornia.network.ClientboundCapsuleLaunchPacket;

import java.util.function.Consumer;

/** The client draws capsule launches through this hook, set from the client entry point. */
public final class TetherClientHooks {
    private static volatile Consumer<ClientboundCapsuleLaunchPacket> launch = packet -> {
    };

    private TetherClientHooks() {
    }

    public static void set(Consumer<ClientboundCapsuleLaunchPacket> handler) {
        launch = handler;
    }

    public static void launch(ClientboundCapsuleLaunchPacket packet) {
        launch.accept(packet);
    }
}
