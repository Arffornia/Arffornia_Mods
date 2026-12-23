package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** The four paths with their first kit, and what became of the player's choice; {@code active} is empty without a path. */
public record ClientboundPathsPacket(Status status, String active, List<Offer> offers) implements CustomPacketPayload {
    public static final Type<ClientboundPathsPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "paths"));

    public enum Status {
        OPEN, CHOSEN, TOO_SOON, UNAVAILABLE;

        static final StreamCodec<ByteBuf, Status> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Status::ordinal);
    }

    public record Offer(String path, List<ItemStack> kit) {
        static final StreamCodec<RegistryFriendlyByteBuf, Offer> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Offer::path,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), Offer::kit,
                Offer::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundPathsPacket> STREAM_CODEC = StreamCodec.composite(
            Status.STREAM_CODEC, ClientboundPathsPacket::status,
            ByteBufCodecs.STRING_UTF8, ClientboundPathsPacket::active,
            Offer.STREAM_CODEC.apply(ByteBufCodecs.list()), ClientboundPathsPacket::offers,
            ClientboundPathsPacket::new);

    public static void handle(ClientboundPathsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().paths(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
