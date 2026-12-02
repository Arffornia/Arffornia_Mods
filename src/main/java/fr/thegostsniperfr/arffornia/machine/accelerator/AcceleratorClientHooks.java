package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.network.ClientboundPylonScreenPacket;

import java.util.function.Consumer;

/** The client opens the pylon screen through this hook, set from the client entry point. */
public final class AcceleratorClientHooks {
    private static volatile Consumer<ClientboundPylonScreenPacket> pylonScreen = packet -> {
    };

    private AcceleratorClientHooks() {
    }

    public static void set(Consumer<ClientboundPylonScreenPacket> pylonScreenHandler) {
        pylonScreen = pylonScreenHandler;
    }

    public static void pylonScreen(ClientboundPylonScreenPacket packet) {
        pylonScreen.accept(packet);
    }
}
