package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** The answer to "What now?", the most pressing first. */
public record ClientboundNextStepsPacket(List<NextStep> steps) implements CustomPacketPayload {
    public static final Type<ClientboundNextStepsPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "next_steps"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundNextStepsPacket> STREAM_CODEC = StreamCodec.composite(
            NextStep.STREAM_CODEC.apply(ByteBufCodecs.list()), ClientboundNextStepsPacket::steps,
            ClientboundNextStepsPacket::new);

    public static void handle(ClientboundNextStepsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().nextSteps(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
