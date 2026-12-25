package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/** The launch post's screen: the team wears another colour, {@code colour} being its place in {@link TeamColour}. */
public record ServerboundTeamColourPacket(BlockPos pos, int colour) implements CustomPacketPayload {

    public static final Type<ServerboundTeamColourPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "team_colour")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundTeamColourPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            ServerboundTeamColourPacket::pos,
            ByteBufCodecs.VAR_INT,
            ServerboundTeamColourPacket::colour,
            ServerboundTeamColourPacket::new
    );

    private static final long COOLDOWN_MS = 250;

    public static void handle(final ServerboundTeamColourPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                processOnServer(player, packet);
            }
        });
    }

    /**
     * Paints the site after validating the colour, that the player has this elevator's menu open, is close to it and is of its team.
     * Must be called on the server thread.
     */
    public static boolean processOnServer(ServerPlayer player, ServerboundTeamColourPacket packet) {
        // First, so that refused requests are limited too: each one writes a log line.
        if (!ServerPayloadChecks.allowRequest(player, "team_colour", COOLDOWN_MS)) {
            return false;
        }
        Optional<TeamColour> colour = TeamColour.byIndex(packet.colour());
        if (colour.isEmpty() || !(player.containerMenu instanceof SpaceElevatorMenu menu)
                || !ServerPayloadChecks.isInteractingWith(player, menu, menu.blockEntity, packet.pos())
                || !ServerPayloadChecks.mayUseMachine(player, menu.blockEntity, packet.pos(), menu.blockEntity.getLinkedProgressionId())) {
            Arffornia.LOGGER.warn("Rejected team colour {} from {} at {}: no such colour, menu not open, out of reach or another team's site.",
                    packet.colour(), player.getName().getString(), packet.pos());
            return false;
        }
        menu.blockEntity.paint(colour.get());
        return true;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
