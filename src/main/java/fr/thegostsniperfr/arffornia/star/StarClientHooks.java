package fr.thegostsniperfr.arffornia.star;

import fr.thegostsniperfr.arffornia.network.ClientboundStarPacket;

import java.util.function.Consumer;

/** The client draws the star through this hook, set from the client entry point. */
public final class StarClientHooks {
    private static volatile Consumer<ClientboundStarPacket> update = packet -> {
    };

    private StarClientHooks() {
    }

    public static void set(Consumer<ClientboundStarPacket> handler) {
        update = handler;
    }

    public static void update(ClientboundStarPacket packet) {
        update.accept(packet);
    }
}
