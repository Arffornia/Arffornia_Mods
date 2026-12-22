package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.launch.LaunchBearing;
import fr.thegostsniperfr.arffornia.launch.LaunchClientHooks;
import fr.thegostsniperfr.arffornia.launch.LaunchLook;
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
 * Teams launch now. Each flight says where this player sees it: from the Elevator itself when the player's client
 * already holds its chunk, else in a rounded compass direction ({@link LaunchBearing}), else nowhere (another
 * dimension, or no Elevator). {@code more} counts the teams beyond {@link #MAX_FLIGHTS}.
 */
public record ClientboundLiveLaunchPacket(LaunchLook look, List<Flight> flights, int more) implements CustomPacketPayload {
    public static final int MAX_FLIGHTS = 3;
    public static final Type<ClientboundLiveLaunchPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "live_launch"));

    /** At most one of {@code bearing} and {@code elevator} is present. */
    public record Flight(Component team, Component progress, Optional<Integer> bearing, Optional<BlockPos> elevator) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Flight> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC, Flight::team,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Flight::progress,
                ByteBufCodecs.optional(ByteBufCodecs.VAR_INT), Flight::bearing,
                ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Flight::elevator,
                Flight::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundLiveLaunchPacket> STREAM_CODEC = StreamCodec.composite(
            LaunchLook.STREAM_CODEC, ClientboundLiveLaunchPacket::look,
            Flight.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_FLIGHTS)), ClientboundLiveLaunchPacket::flights,
            ByteBufCodecs.VAR_INT, ClientboundLiveLaunchPacket::more,
            ClientboundLiveLaunchPacket::new);

    public static void handle(ClientboundLiveLaunchPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> LaunchClientHooks.show(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
