package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * One achievement toast (spec 024): an unlock, a secret found, the half-way progress of a counter, or the single
 * summary of backfilled badges; also a path quest done and a path level reached (spec 027), a contract share (spec 033). {@code title} and {@code detail} are already in the player's language.
 */
public record ClientboundAchievementToastPacket(Kind kind, ItemStack icon, String tier, Component title, Component detail) implements CustomPacketPayload {
    public static final Type<ClientboundAchievementToastPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "achievement_toast"));

    public enum Kind {
        UNLOCKED, SECRET, PROGRESS, BACKFILL, QUEST, LEVEL, CONTRACT;

        static final StreamCodec<ByteBuf, Kind> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Kind::ordinal);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundAchievementToastPacket> STREAM_CODEC = StreamCodec.composite(
            Kind.STREAM_CODEC, ClientboundAchievementToastPacket::kind,
            ItemStack.OPTIONAL_STREAM_CODEC, ClientboundAchievementToastPacket::icon,
            ByteBufCodecs.STRING_UTF8, ClientboundAchievementToastPacket::tier,
            ComponentSerialization.STREAM_CODEC, ClientboundAchievementToastPacket::title,
            ComponentSerialization.STREAM_CODEC, ClientboundAchievementToastPacket::detail,
            ClientboundAchievementToastPacket::new);

    public static void handle(ClientboundAchievementToastPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> AchievementClientHooks.toast(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
