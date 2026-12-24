package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ServerboundBuildElevatorPacket(BlockPos pos) implements CustomPacketPayload {

    public static final Type<ServerboundBuildElevatorPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "build_elevator")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundBuildElevatorPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            ServerboundBuildElevatorPacket::pos,
            ServerboundBuildElevatorPacket::new
    );

    private static final long COOLDOWN_MS = 500;

    public static void handle(final ServerboundBuildElevatorPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                processOnServer(player, packet);
            }
        });
    }

    /**
     * Builds the next phase after validating that the player has this elevator's menu open and is close to it.
     * Must be called on the server thread.
     *
     * @return true if the build was handed to the block entity.
     */
    public static boolean processOnServer(ServerPlayer player, ServerboundBuildElevatorPacket packet) {
        // First, so that refused requests are limited too: each one writes a log line.
        if (!ServerPayloadChecks.allowRequest(player, "build_elevator", COOLDOWN_MS)) {
            return false;
        }
        if (player.containerMenu instanceof SpaceElevatorMenu menu && !ServerPayloadChecks.mayUseMachine(player, menu.blockEntity, packet.pos(), menu.blockEntity.getLinkedProgressionId())) {
            Arffornia.LOGGER.warn("Rejected Space Elevator build from {} at {}: the machine is not usable by this player (another team's, or unlinked, loading or retired).",
                    player.getName().getString(), packet.pos());
            return false;
        }
        if (!(player.containerMenu instanceof SpaceElevatorMenu menu)
                || !ServerPayloadChecks.isInteractingWith(player, menu, menu.blockEntity, packet.pos())) {
            Arffornia.LOGGER.warn("Rejected Space Elevator build from {} at {}: menu not open or out of reach.",
                    player.getName().getString(), packet.pos());
            return false;
        }
        menu.blockEntity.buildNextPhase(player);
        return true;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}