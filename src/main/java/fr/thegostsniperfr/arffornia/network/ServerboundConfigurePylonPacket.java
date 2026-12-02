package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonConfig;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A change from the pylon screen: role, boost level and colour tag, or taking the pylon out of its ring. Checked by {@link PylonConfig#apply}. */
public record ServerboundConfigurePylonPacket(BlockPos pos, PylonRole role, int boost, int colour, boolean unlink) implements CustomPacketPayload {
    public static final Type<ServerboundConfigurePylonPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "configure_pylon"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundConfigurePylonPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundConfigurePylonPacket::pos,
            PylonRole.STREAM_CODEC, ServerboundConfigurePylonPacket::role,
            ByteBufCodecs.VAR_INT, ServerboundConfigurePylonPacket::boost,
            ByteBufCodecs.VAR_INT, ServerboundConfigurePylonPacket::colour,
            ByteBufCodecs.BOOL, ServerboundConfigurePylonPacket::unlink,
            ServerboundConfigurePylonPacket::new);

    public static void handle(ServerboundConfigurePylonPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && ServerPayloadChecks.isNear(player, packet.pos())) {
                PylonConfig.handle(player, packet.pos(), packet.role(), packet.boost(), packet.colour(), packet.unlink());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
