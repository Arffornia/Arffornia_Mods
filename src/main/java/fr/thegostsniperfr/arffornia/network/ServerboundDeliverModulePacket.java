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

public record ServerboundDeliverModulePacket(BlockPos pos) implements CustomPacketPayload {

    public static final Type<ServerboundDeliverModulePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "deliver_module")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundDeliverModulePacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            ServerboundDeliverModulePacket::pos,
            ServerboundDeliverModulePacket::new
    );

    private static final long COOLDOWN_MS = 500;

    public static void handle(final ServerboundDeliverModulePacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                processOnServer(player, packet);
            }
        });
    }

    /**
     * Delivers what the player and the storage hold for the Noyau module after validating that the player has this elevator's menu open and is close to it.
     * Must be called on the server thread.
     *
     * @return true if the delivery was handed to the block entity.
     */
    public static boolean processOnServer(ServerPlayer player, ServerboundDeliverModulePacket packet) {
        // First, so that refused requests are limited too: each one writes a log line.
        if (!ServerPayloadChecks.allowRequest(player, "deliver_module", COOLDOWN_MS)) {
            return false;
        }
        if (player.containerMenu instanceof SpaceElevatorMenu menu && !ServerPayloadChecks.mayUseMachine(player, menu.blockEntity, packet.pos(), menu.blockEntity.getLinkedProgressionId())) {
            Arffornia.LOGGER.warn("Rejected Noyau delivery from {} at {}: the machine is not usable by this player (another team's, or unlinked, loading or retired).",
                    player.getName().getString(), packet.pos());
            return false;
        }
        if (!(player.containerMenu instanceof SpaceElevatorMenu menu)
                || !ServerPayloadChecks.isInteractingWith(player, menu, menu.blockEntity, packet.pos())) {
            Arffornia.LOGGER.warn("Rejected Noyau delivery from {} at {}: menu not open or out of reach.",
                    player.getName().getString(), packet.pos());
            return false;
        }
        menu.blockEntity.noyauHandler().feedAll(player);
        return true;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}