package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A firework burst in the tier's colours above a player who unlocked an achievement, or above a launch post. Client particles only: no
 * entity, no damage, no block change (spec 024 "The firework").
 */
public record ClientboundAchievementFireworkPacket(double x, double y, double z, String tier) implements CustomPacketPayload {
    public static final Type<ClientboundAchievementFireworkPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "achievement_firework"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundAchievementFireworkPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, ClientboundAchievementFireworkPacket::x,
            ByteBufCodecs.DOUBLE, ClientboundAchievementFireworkPacket::y,
            ByteBufCodecs.DOUBLE, ClientboundAchievementFireworkPacket::z,
            ByteBufCodecs.STRING_UTF8, ClientboundAchievementFireworkPacket::tier,
            ClientboundAchievementFireworkPacket::new);

    public static void handle(ClientboundAchievementFireworkPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> AchievementClientHooks.firework(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
