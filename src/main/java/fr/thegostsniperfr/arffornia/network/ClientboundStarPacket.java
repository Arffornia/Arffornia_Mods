package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.star.StarClientHooks;
import fr.thegostsniperfr.arffornia.star.StarState;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The star's whole state, sent at login and after each lift. {@code arrival}: a new piece has just docked. */
public record ClientboundStarPacket(int pieces, int teams, boolean arrival) implements CustomPacketPayload {
    public ClientboundStarPacket {
        pieces = Mth.clamp(pieces, 0, StarState.TOTAL);
        teams = Mth.clamp(teams, 0, StarState.MAX_TEAMS);
    }

    public static final Type<ClientboundStarPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "star"));
    public static final StreamCodec<ByteBuf, ClientboundStarPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundStarPacket::pieces,
            ByteBufCodecs.VAR_INT, ClientboundStarPacket::teams,
            ByteBufCodecs.BOOL, ClientboundStarPacket::arrival,
            ClientboundStarPacket::new);

    public static void handle(ClientboundStarPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> StarClientHooks.update(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
