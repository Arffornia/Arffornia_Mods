package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;
import java.util.function.Consumer;

/** The rocket show of the player's level, or none. The client computes every picture of it from the world clock. */
public record ClientboundRocketShowPacket(Optional<RocketShow> show) implements CustomPacketPayload {
    public static final Type<ClientboundRocketShowPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "rocket_show"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundRocketShowPacket> STREAM_CODEC =
            RocketShow.STREAM_CODEC.apply(ByteBufCodecs::optional).map(ClientboundRocketShowPacket::new, ClientboundRocketShowPacket::show);

    /** Set by the client entry point; a dedicated server never receives this packet. */
    public static Consumer<Optional<RocketShow>> receiver = show -> { };

    public static void handle(ClientboundRocketShowPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> receiver.accept(packet.show()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
