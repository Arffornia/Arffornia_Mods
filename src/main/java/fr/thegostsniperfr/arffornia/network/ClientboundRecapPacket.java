package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.function.Consumer;

/**
 * "While you were away", in the player's language: the most useful facts first, then the next step, empty when there is none.
 */
public record ClientboundRecapPacket(List<String> facts, String next) implements CustomPacketPayload {
    /** The website names every teammate who helped, without a limit of its own: enough for about thirty. */
    public static final int LONGEST_TEXT = 600;
    public static final Type<ClientboundRecapPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "recap"));

    public static final StreamCodec<ByteBuf, ClientboundRecapPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(LONGEST_TEXT).apply(ByteBufCodecs.list()), ClientboundRecapPacket::facts,
            ByteBufCodecs.stringUtf8(LONGEST_TEXT), ClientboundRecapPacket::next,
            ClientboundRecapPacket::new);

    private static volatile Consumer<ClientboundRecapPacket> onClient = packet -> {
    };

    /** Registered from the client: this class also loads on a dedicated server. */
    public static void showWith(Consumer<ClientboundRecapPacket> shown) {
        onClient = shown;
    }

    public static void handle(ClientboundRecapPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
