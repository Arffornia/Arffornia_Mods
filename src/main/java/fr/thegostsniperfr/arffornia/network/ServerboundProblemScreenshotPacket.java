package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.report.ProblemReports;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** The next part of the screenshot announced by a {@link ServerboundProblemReportPacket}; parts arrive in order. */
public record ServerboundProblemScreenshotPacket(UUID reportId, byte[] part) implements CustomPacketPayload {
    public static final Type<ServerboundProblemScreenshotPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "problem_screenshot"));
    public static final StreamCodec<ByteBuf, ServerboundProblemScreenshotPacket> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ServerboundProblemScreenshotPacket::reportId,
            ByteBufCodecs.byteArray(ProblemReports.PART_BYTES), ServerboundProblemScreenshotPacket::part,
            ServerboundProblemScreenshotPacket::new);

    public static void handle(ServerboundProblemScreenshotPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && ServerPayloadChecks.isPlaying(player)) {
                ProblemReports.receiveScreenshotPart(player, packet.reportId(), packet.part());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
