package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.multiblock.MachinePorts;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A row of a machine screen's Ports panel switched on or off. Names the open menu and a port index only: which block
 * and which faces it acts on are read on the server from the menu ({@link MachineMenu#setPortEnabled}).
 */
public record ServerboundTogglePortPacket(int containerId, int port, boolean enabled) implements CustomPacketPayload {
    public static final Type<ServerboundTogglePortPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "toggle_port"));

    public static final StreamCodec<ByteBuf, ServerboundTogglePortPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundTogglePortPacket::containerId,
            ByteBufCodecs.VAR_INT, ServerboundTogglePortPacket::port,
            ByteBufCodecs.BOOL, ServerboundTogglePortPacket::enabled,
            ServerboundTogglePortPacket::new);

    public static void handle(ServerboundTogglePortPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                apply(player, packet);
            }
        });
    }

    /** Applies the toggle when every check passes; returns whether a port changed. Server thread only. */
    public static boolean apply(ServerPlayer player, ServerboundTogglePortPacket packet) {
        if (!(player.containerMenu instanceof MachineMenu menu) || menu.containerId != packet.containerId()
                || packet.port() < 0 || packet.port() >= Math.min(menu.ports().size(), MachinePorts.MAX)) {
            return false;
        }
        if (!ServerPayloadChecks.mayConfigureMachine(player, menu, menu.machine())) {
            return false;
        }
        return menu.setPortEnabled(packet.port(), packet.enabled());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
