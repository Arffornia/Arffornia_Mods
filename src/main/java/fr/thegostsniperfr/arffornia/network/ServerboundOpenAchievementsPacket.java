package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The pause-screen button asks for the Achievements screen; the server answers with its data. */
public record ServerboundOpenAchievementsPacket() implements CustomPacketPayload {
    public static final Type<ServerboundOpenAchievementsPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "open_achievements"));
    public static final StreamCodec<ByteBuf, ServerboundOpenAchievementsPacket> STREAM_CODEC = StreamCodec.unit(new ServerboundOpenAchievementsPacket());

    public static void handle(ServerboundOpenAchievementsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && ServerPayloadChecks.allowRequest(player, "achievements", 500)) {
                Achievements.openScreen(player);
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
