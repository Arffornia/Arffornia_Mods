package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.function.Consumer;

/**
 * What a launch brings the team, one card each: a key, a gift, what a teammate achieved. The chat keeps one line for the
 * launch itself.
 */
public record ClientboundTeamNewsPacket(ItemStack icon, Component title, List<Component> lines) implements CustomPacketPayload {
    public static final Type<ClientboundTeamNewsPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "team_news"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundTeamNewsPacket> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC, ClientboundTeamNewsPacket::icon,
            ComponentSerialization.STREAM_CODEC, ClientboundTeamNewsPacket::title,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), ClientboundTeamNewsPacket::lines,
            ClientboundTeamNewsPacket::new);

    private static volatile Consumer<ClientboundTeamNewsPacket> onClient = packet -> {
    };

    /** Registered from the client: this class also loads on a dedicated server. */
    public static void showWith(Consumer<ClientboundTeamNewsPacket> shown) {
        onClient = shown;
    }

    public static void handle(ClientboundTeamNewsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
