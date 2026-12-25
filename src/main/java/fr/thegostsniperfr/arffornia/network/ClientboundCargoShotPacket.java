package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.function.Consumer;

/** A goal left from a site that has no rocket yet: its pallets fly up from the quay of the launch post at {@code post}, for whoever is near. */
public record ClientboundCargoShotPacket(BlockPos post, List<ItemStack> goods) implements CustomPacketPayload {
    public static final Type<ClientboundCargoShotPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "cargo_shot"));
    /** As many as a pallet shows. */
    public static final int MOST_GOODS = 6;

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundCargoShotPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClientboundCargoShotPacket::post,
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(MOST_GOODS)), ClientboundCargoShotPacket::goods,
            ClientboundCargoShotPacket::new);

    private static volatile Consumer<ClientboundCargoShotPacket> onClient = packet -> {
    };

    /** Registered from the client: this class also loads on a dedicated server. */
    public static void showWith(Consumer<ClientboundCargoShotPacket> shown) {
        onClient = shown;
    }

    public static void handle(ClientboundCargoShotPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
