package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * What the player chose on a tutorial card, the menu, the chip, a key or the pause screen. {@code arg} is a welcome
 * choice, a tutorial id, a tip category or a player UUID; {@link TutorialUi#request} checks it against the player's state.
 */
public record ServerboundTutorialRequestPacket(Request request, String arg) implements CustomPacketPayload {
    public static final Type<ServerboundTutorialRequestPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial_request"));
    private static final int MAX_ARG = 128;

    public enum Request {
        WELCOME, OPEN_MENU, BEGIN, SKIP_TUTORIAL, LEAVE, SKIP_STEP, TIPS_ON, TIPS_OFF, QUEUE_GO, QUEUE_LATER, RESUME, CHIP_CLOSE, FRIEND, FRIEND_ACCEPT, FRIEND_DECLINE, TELEPORT, PREVIOUS_STEP, RESTART, PREVIEW, PATHS, PATH_CHOICE, NEXT_STEPS, LESSON_LATER, TIPS_KNOWN;

        static final StreamCodec<ByteBuf, Request> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Request::ordinal);
    }

    public static final StreamCodec<ByteBuf, ServerboundTutorialRequestPacket> STREAM_CODEC = StreamCodec.composite(
            Request.STREAM_CODEC, ServerboundTutorialRequestPacket::request,
            ByteBufCodecs.stringUtf8(MAX_ARG), ServerboundTutorialRequestPacket::arg,
            ServerboundTutorialRequestPacket::new);

    public static ServerboundTutorialRequestPacket of(Request request) {
        return new ServerboundTutorialRequestPacket(request, "");
    }

    public static void handle(ServerboundTutorialRequestPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && ServerPayloadChecks.allowRequest(player, "tutorial_request", 150)) {
                TutorialUi.request(player, packet.request(), packet.arg());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
