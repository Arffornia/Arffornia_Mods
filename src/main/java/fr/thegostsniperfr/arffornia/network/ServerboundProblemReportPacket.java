package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.report.ProblemReports;
import fr.thegostsniperfr.arffornia.report.ReportText;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.UUID;

/**
 * A problem a player reports. Who, where and what they look at is not in here: the server fills it in. A screenshot of
 * {@code screenshotBytes} (0: none) follows in {@link ServerboundProblemScreenshotPacket}s.
 */
public record ServerboundProblemReportPacket(UUID id, String message, ClientFacts client, List<String> errorLines, int screenshotBytes)
        implements CustomPacketPayload {
    public static final Type<ServerboundProblemReportPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "problem_report"));

    /** {@code launcherVersion} is empty when the game was not started by the launcher. */
    public record ClientFacts(String modVersion, String launcherVersion, int fps, int memoryUsedMb, int memoryMaxMb) {
        static final StreamCodec<ByteBuf, ClientFacts> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(ReportText.MAX_VERSION), ClientFacts::modVersion,
                ByteBufCodecs.stringUtf8(ReportText.MAX_VERSION), ClientFacts::launcherVersion,
                ByteBufCodecs.VAR_INT, ClientFacts::fps,
                ByteBufCodecs.VAR_INT, ClientFacts::memoryUsedMb,
                ByteBufCodecs.VAR_INT, ClientFacts::memoryMaxMb,
                ClientFacts::new);
    }

    public static final StreamCodec<ByteBuf, ServerboundProblemReportPacket> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ServerboundProblemReportPacket::id,
            ByteBufCodecs.stringUtf8(ReportText.MAX_MESSAGE), ServerboundProblemReportPacket::message,
            ClientFacts.STREAM_CODEC, ServerboundProblemReportPacket::client,
            ByteBufCodecs.stringUtf8(ReportText.MAX_ERROR_LINE).apply(ByteBufCodecs.list(ReportText.MAX_ERROR_LINES)), ServerboundProblemReportPacket::errorLines,
            ByteBufCodecs.VAR_INT, ServerboundProblemReportPacket::screenshotBytes,
            ServerboundProblemReportPacket::new);

    public static void handle(ServerboundProblemReportPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && ServerPayloadChecks.isPlaying(player)) {
                ProblemReports.receive(player, packet);
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
