package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.cosmetic.Outfit;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;
import java.util.function.Consumer;

/** What to draw on a player; sent to them and to who sees them. */
public record ClientboundOutfitPacket(UUID player, Outfit outfit) implements CustomPacketPayload {
    public static final Type<ClientboundOutfitPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "outfit"));

    public static final StreamCodec<ByteBuf, ClientboundOutfitPacket> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ClientboundOutfitPacket::player,
            Outfit.STREAM_CODEC, ClientboundOutfitPacket::outfit,
            ClientboundOutfitPacket::new);

    private static volatile Consumer<ClientboundOutfitPacket> onClient = packet -> {
    };

    /** Registered from the client: this class also loads on a dedicated server. */
    public static void showWith(Consumer<ClientboundOutfitPacket> shown) {
        onClient = shown;
    }

    public static void handle(ClientboundOutfitPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
