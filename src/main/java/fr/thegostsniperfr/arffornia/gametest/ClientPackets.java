package fr.thegostsniperfr.arffornia.gametest;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.stream.Stream;

/** What the server sent to a test player's client. */
final class ClientPackets {
    private ClientPackets() {
    }

    /**
     * The payloads of a type, oldest first. The server holds back the flush of the players it knows until the end of
     * its tick, and GameTests run inside the tick: without a flush here, a test that acts and reads in the same tick
     * sees the packets only when its player joined in that very tick.
     */
    static <T extends CustomPacketPayload> Stream<T> sentTo(ServerPlayer player, Class<T> type) {
        return vanillaSentTo(player, ClientboundCustomPayloadPacket.class).map(ClientboundCustomPayloadPacket::payload).filter(type::isInstance).map(type::cast);
    }

    /** The same for packets of the game itself. */
    static <T extends Packet<?>> Stream<T> vanillaSentTo(ServerPlayer player, Class<T> type) {
        player.connection.getConnection().flushChannel();
        return ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().stream().filter(type::isInstance).map(type::cast);
    }

    /** Every test player stays in memory until the last test, with all it was sent: whole chunks would fill the heap. */
    static void dropChunks(ServerPlayer player) {
        player.connection.getConnection().flushChannel();
        ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().removeIf(ClientboundLevelChunkWithLightPacket.class::isInstance);
    }
}
