package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.station.TetherClientHooks;
import fr.thegostsniperfr.arffornia.zone.ZoneManifest.Tether.Section;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * A milestone capsule leaves the station's tether: the tether's centre and its block radius from each height up (for
 * the light wave hugging it), where the capsule launches, the height it docks at, the milestone's stage (its colour, 0
 * for a test launch) and the label shown at the base. One packet per launch; the client animates the whole climb.
 */
public record ClientboundCapsuleLaunchPacket(double axisX, double axisZ, List<Section> sections, double x, double y, double z,
                                             double summitY, int stage, Component label) implements CustomPacketPayload {
    public static final Type<ClientboundCapsuleLaunchPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "capsule_launch"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Section> SECTION_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Section::fromY,
            ByteBufCodecs.VAR_INT, Section::radius,
            Section::new);

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundCapsuleLaunchPacket> STREAM_CODEC =
            StreamCodec.ofMember(ClientboundCapsuleLaunchPacket::write, ClientboundCapsuleLaunchPacket::read);

    private static ClientboundCapsuleLaunchPacket read(RegistryFriendlyByteBuf buf) {
        return new ClientboundCapsuleLaunchPacket(buf.readDouble(), buf.readDouble(), SECTION_CODEC.apply(ByteBufCodecs.list(16)).decode(buf),
                buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(),
                ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf));
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(axisX);
        buf.writeDouble(axisZ);
        SECTION_CODEC.apply(ByteBufCodecs.list(16)).encode(buf, sections);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeDouble(summitY);
        buf.writeVarInt(stage);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, label);
    }

    public static void handle(ClientboundCapsuleLaunchPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TetherClientHooks.launch(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
