package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The one thing to do next, for a player home from the tour whom no page or tutorial step tells it. */
public record ClientboundAfterTourPacket(NextStep next) implements CustomPacketPayload {
    public static final Type<ClientboundAfterTourPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "after_tour"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundAfterTourPacket> STREAM_CODEC = StreamCodec.composite(
            NextStep.STREAM_CODEC, ClientboundAfterTourPacket::next, ClientboundAfterTourPacket::new);

    public static void handle(ClientboundAfterTourPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().afterTour(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
