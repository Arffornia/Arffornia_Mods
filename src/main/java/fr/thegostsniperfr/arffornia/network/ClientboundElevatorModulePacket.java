package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/** What the Noyau module of the open Space Elevator holds changed; empty when the website has not described it.
 * {@code goalBefore} is the title, in the player's language, of the goal to finish before its parts can be made. */
public record ClientboundElevatorModulePacket(int containerId, Optional<StageModule> module, Optional<String> goalBefore) implements CustomPacketPayload {
    public static final Type<ClientboundElevatorModulePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "elevator_module")
    );

    public static final StreamCodec<ByteBuf, ClientboundElevatorModulePacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundElevatorModulePacket::containerId,
            StageModule.STREAM_CODEC.apply(ByteBufCodecs::optional), ClientboundElevatorModulePacket::module,
            ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8), ClientboundElevatorModulePacket::goalBefore,
            ClientboundElevatorModulePacket::new
    );

    public static void handle(final ClientboundElevatorModulePacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof SpaceElevatorMenu menu && menu.containerId == packet.containerId()) {
                menu.showModule(packet.module().orElse(null), packet.goalBefore().orElse(null));
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
