package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.report.ReportClientHooks;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Status;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** What became of a problem report; {@code value} is its number, or the minutes to wait at the limit. */
public record ClientboundProblemReportResultPacket(UUID id, Status status, int value) implements CustomPacketPayload {
    public static final Type<ClientboundProblemReportResultPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "problem_report_result"));
    public static final StreamCodec<ByteBuf, ClientboundProblemReportResultPacket> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ClientboundProblemReportResultPacket::id,
            ByteBufCodecs.VAR_INT.map(i -> Status.values()[Math.floorMod(i, Status.values().length)], Status::ordinal), ClientboundProblemReportResultPacket::status,
            ByteBufCodecs.VAR_INT, ClientboundProblemReportResultPacket::value,
            ClientboundProblemReportResultPacket::new);

    public static void handle(ClientboundProblemReportResultPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ReportClientHooks.sink().result(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
