package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * The team's launch site changed near the player: one notification whatever happened at once.
 *
 * @param phase   the build step just finished, or 0
 * @param level   the level the site just grew to, or 0
 * @param isMoved the player stood in the way and was moved beside the site
 */
public record ClientboundSiteNoticePacket(int phase, int level, boolean isMoved) implements CustomPacketPayload {
    public static final Type<ClientboundSiteNoticePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "site_notice"));

    public static final StreamCodec<ByteBuf, ClientboundSiteNoticePacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundSiteNoticePacket::phase,
            ByteBufCodecs.VAR_INT, ClientboundSiteNoticePacket::level,
            ByteBufCodecs.BOOL, ClientboundSiteNoticePacket::isMoved,
            ClientboundSiteNoticePacket::new);

    private static volatile Consumer<ClientboundSiteNoticePacket> onClient = packet -> {
    };

    /** Registered from the client: this class also loads on a dedicated server. */
    public static void showWith(Consumer<ClientboundSiteNoticePacket> shown) {
        onClient = shown;
    }

    public static void handle(ClientboundSiteNoticePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
