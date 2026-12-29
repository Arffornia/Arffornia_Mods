package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * A rocket leaves in the player's dimension, one packet per launch: the whole flight follows from {@code show} and the
 * world clock. A client that has the site itself draws that one and ignores this.
 *
 * @param post the launch post, whose chunk the client may not have
 * @param team the team's name, or empty when nobody knows it
 */
public record ClientboundFarLaunchPacket(BlockPos post, Direction facing, RocketShow show, TeamColour colour, String team) implements CustomPacketPayload {
    public static final int LONGEST_NAME = 32;
    public static final Type<ClientboundFarLaunchPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "far_launch"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundFarLaunchPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClientboundFarLaunchPacket::post,
            Direction.STREAM_CODEC, ClientboundFarLaunchPacket::facing,
            ByteBufCodecs.fromCodec(RocketShow.CODEC), ClientboundFarLaunchPacket::show,
            ByteBufCodecs.fromCodec(TeamColour.CODEC), ClientboundFarLaunchPacket::colour,
            ByteBufCodecs.stringUtf8(LONGEST_NAME), ClientboundFarLaunchPacket::team,
            ClientboundFarLaunchPacket::new);

    private static volatile Consumer<ClientboundFarLaunchPacket> onClient = packet -> {
    };

    /** Registered from the client: this class also loads on a dedicated server. */
    public static void showWith(Consumer<ClientboundFarLaunchPacket> shown) {
        onClient = shown;
    }

    public static void handle(ClientboundFarLaunchPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
