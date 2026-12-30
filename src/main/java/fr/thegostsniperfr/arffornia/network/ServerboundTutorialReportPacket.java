package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialFormat;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * What the server cannot see (spec 023 Architecture): a screen opened, the arrival cinematic ended, {@code Continue}
 * pressed. Only client triggers are accepted, and the engine lets them complete only a step that waits on them. Outside
 * a tutorial only the pause menu closed counts: a tip waits on it.
 */
public record ServerboundTutorialReportPacket(String trigger, String screen) implements CustomPacketPayload {
    public static final Type<ServerboundTutorialReportPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial_report"));
    private static final Pattern SCREEN_ID = Pattern.compile("[a-z0-9_]{0,32}");

    public static final StreamCodec<ByteBuf, ServerboundTutorialReportPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(32), ServerboundTutorialReportPacket::trigger,
            ByteBufCodecs.stringUtf8(32), ServerboundTutorialReportPacket::screen,
            ServerboundTutorialReportPacket::new);

    static boolean valid(String trigger, String screen) {
        TutorialFormat.Trigger type = TutorialFormat.TRIGGERS.get(trigger);
        return type != null && type.source() == TutorialFormat.Source.CLIENT && SCREEN_ID.matcher(screen).matches();
    }

    static boolean counts(String trigger, boolean isInTutorial) {
        return isInTutorial || "pause_menu_closed".equals(trigger);
    }

    public static void handle(ServerboundTutorialReportPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !valid(packet.trigger(), packet.screen())
                    || !counts(packet.trigger(), Tutorials.sessionOf(player.getUUID()).isPresent()) || !ServerPayloadChecks.allowRequest(player, "tutorial_report", 100)) {
                return;
            }
            if ("cinematic_done".equals(packet.trigger())) {
                TutorialUi.cinematicEnded(player);
            }
            Tutorials.clientReport(player, packet.screen().isEmpty() ? TriggerEvent.of(packet.trigger())
                    : TriggerEvent.of(packet.trigger(), Map.of("screen", packet.screen())));
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
