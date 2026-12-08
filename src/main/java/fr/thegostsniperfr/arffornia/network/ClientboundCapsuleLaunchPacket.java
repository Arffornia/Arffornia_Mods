package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.station.TetherClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A milestone capsule leaves the station's tether: where it launches, the height it docks at, the milestone's stage
 * (its trail colour, 0 for a test launch) and the label shown at the base. One packet per launch; the client animates
 * the whole climb from it.
 */
public record ClientboundCapsuleLaunchPacket(double x, double y, double z, double summitY, int stage, Component label)
        implements CustomPacketPayload {
    public static final Type<ClientboundCapsuleLaunchPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "capsule_launch"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundCapsuleLaunchPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, ClientboundCapsuleLaunchPacket::x,
            ByteBufCodecs.DOUBLE, ClientboundCapsuleLaunchPacket::y,
            ByteBufCodecs.DOUBLE, ClientboundCapsuleLaunchPacket::z,
            ByteBufCodecs.DOUBLE, ClientboundCapsuleLaunchPacket::summitY,
            ByteBufCodecs.VAR_INT, ClientboundCapsuleLaunchPacket::stage,
            ComponentSerialization.TRUSTED_STREAM_CODEC, ClientboundCapsuleLaunchPacket::label,
            ClientboundCapsuleLaunchPacket::new);

    public static void handle(ClientboundCapsuleLaunchPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TetherClientHooks.launch(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
