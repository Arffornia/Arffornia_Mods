package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.report.ReportClientHooks;
import fr.thegostsniperfr.arffornia.report.ReportText;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** {@code /bug}: opens the report screen with what the player already typed. */
public record ClientboundOpenProblemReportPacket(String message) implements CustomPacketPayload {
    public static final Type<ClientboundOpenProblemReportPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "open_problem_report"));
    public static final StreamCodec<ByteBuf, ClientboundOpenProblemReportPacket> STREAM_CODEC = ByteBufCodecs.stringUtf8(ReportText.MAX_MESSAGE)
            .map(ClientboundOpenProblemReportPacket::new, ClientboundOpenProblemReportPacket::message);

    public static void handle(ClientboundOpenProblemReportPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ReportClientHooks.sink().open(packet.message()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
