package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/** Tells a player, once, that their team is at a new stage: how many of its goals they can pick now, whether they still have one to finish, and whether its rocket lifts off right now. */
public record ClientboundStageOpenedPacket(int stage, int goals, boolean hasGoal, boolean isLiftingOff) implements CustomPacketPayload {
    public static final Type<ClientboundStageOpenedPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "stage_opened"));

    public static final StreamCodec<ByteBuf, ClientboundStageOpenedPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundStageOpenedPacket::stage,
            ByteBufCodecs.VAR_INT, ClientboundStageOpenedPacket::goals,
            ByteBufCodecs.BOOL, ClientboundStageOpenedPacket::hasGoal,
            ByteBufCodecs.BOOL, ClientboundStageOpenedPacket::isLiftingOff,
            ClientboundStageOpenedPacket::new);

    private static volatile Consumer<ClientboundStageOpenedPacket> onClient = packet -> {
    };

    /** Registered from the client: this class also loads on a dedicated server. */
    public static void showWith(Consumer<ClientboundStageOpenedPacket> shown) {
        onClient = shown;
    }

    public static void handle(ClientboundStageOpenedPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
