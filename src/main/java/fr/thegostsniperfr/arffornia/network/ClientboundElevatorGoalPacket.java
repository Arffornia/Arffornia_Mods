package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The team's goal changed while the player has a Space Elevator open. */
public record ClientboundElevatorGoalPacket(int containerId, ElevatorGoal goal) implements CustomPacketPayload {
    public static final Type<ClientboundElevatorGoalPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "elevator_goal")
    );

    public static final StreamCodec<ByteBuf, ClientboundElevatorGoalPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundElevatorGoalPacket::containerId,
            ElevatorGoal.STREAM_CODEC, ClientboundElevatorGoalPacket::goal,
            ClientboundElevatorGoalPacket::new
    );

    public static void handle(final ClientboundElevatorGoalPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof SpaceElevatorMenu menu && menu.containerId == packet.containerId()) {
                menu.showGoal(packet.goal());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
