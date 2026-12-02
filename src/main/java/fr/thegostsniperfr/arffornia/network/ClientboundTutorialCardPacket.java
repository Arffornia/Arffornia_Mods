package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A card or HUD state of spec 023 outside a step: the welcome card, the queue for a tour room, the room offer, the
 * resume offer after a disconnect, a short notice, the Tutorial chip, a friend's team request and the one teleport
 * offered after it ({@code tutorial} then holds the other player's UUID).
 *
 * @param title   the tutorial's name, or the notice text
 * @param number  the queue position, the step to resume at, or the chip's seconds left
 * @param seconds the queue wait estimate in minutes, or how long the room offer waits
 */
public record ClientboundTutorialCardPacket(Card card, String tutorial, Component title, int number, int seconds) implements CustomPacketPayload {
    public static final Type<ClientboundTutorialCardPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial_card"));

    public enum Card {
        WELCOME, QUEUED, ROOM_READY, RESUME, NOTICE, CHIP, OPEN_RULES, FRIEND_REQUEST, TELEPORT;

        static final StreamCodec<ByteBuf, Card> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Card::ordinal);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundTutorialCardPacket> STREAM_CODEC = StreamCodec.composite(
            Card.STREAM_CODEC, ClientboundTutorialCardPacket::card,
            ByteBufCodecs.STRING_UTF8, ClientboundTutorialCardPacket::tutorial,
            ComponentSerialization.STREAM_CODEC, ClientboundTutorialCardPacket::title,
            ByteBufCodecs.VAR_INT, ClientboundTutorialCardPacket::number,
            ByteBufCodecs.VAR_INT, ClientboundTutorialCardPacket::seconds,
            ClientboundTutorialCardPacket::new);

    public static ClientboundTutorialCardPacket of(Card card) {
        return new ClientboundTutorialCardPacket(card, "", Component.empty(), 0, 0);
    }

    public static void handle(ClientboundTutorialCardPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().card(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
