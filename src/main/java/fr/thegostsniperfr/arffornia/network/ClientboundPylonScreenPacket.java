package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.machine.accelerator.AcceleratorClientHooks;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Optional;

/**
 * Opens or refreshes the pylon screen (spec 022): the pylon's settings, its ring and its two neighbours, and which
 * roles its progression has unlocked (bit {@code i} for role {@code i}).
 */
public record ClientboundPylonScreenPacket(BlockPos pos, Component name, PylonRole role, int boost, int colour, int maxBend,
                                           Optional<BlockPos> injector, List<BlockPos> neighbours, int unlockedRoles)
        implements CustomPacketPayload {
    public static final Type<ClientboundPylonScreenPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "pylon_screen"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundPylonScreenPacket> STREAM_CODEC = StreamCodec.of(
            ClientboundPylonScreenPacket::write, ClientboundPylonScreenPacket::read);
    private static final StreamCodec<RegistryFriendlyByteBuf, List<BlockPos>> NEIGHBOURS = BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(2)).cast();

    private static void write(RegistryFriendlyByteBuf buf, ClientboundPylonScreenPacket packet) {
        BlockPos.STREAM_CODEC.encode(buf, packet.pos);
        ComponentSerialization.STREAM_CODEC.encode(buf, packet.name);
        PylonRole.STREAM_CODEC.encode(buf, packet.role);
        buf.writeVarInt(packet.boost);
        buf.writeVarInt(packet.colour);
        buf.writeVarInt(packet.maxBend);
        buf.writeOptional(packet.injector, (out, pos) -> out.writeBlockPos(pos));
        NEIGHBOURS.encode(buf, packet.neighbours);
        buf.writeVarInt(packet.unlockedRoles);
    }

    private static ClientboundPylonScreenPacket read(RegistryFriendlyByteBuf buf) {
        return new ClientboundPylonScreenPacket(BlockPos.STREAM_CODEC.decode(buf), ComponentSerialization.STREAM_CODEC.decode(buf),
                PylonRole.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readOptional(in -> in.readBlockPos()),
                NEIGHBOURS.decode(buf), buf.readVarInt());
    }

    public boolean isUnlocked(PylonRole candidate) {
        return (unlockedRoles & 1 << candidate.ordinal()) != 0;
    }

    public static void handle(ClientboundPylonScreenPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> AcceleratorClientHooks.pylonScreen(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
