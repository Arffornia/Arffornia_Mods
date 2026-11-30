package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * The Achievements screen of one player (spec 024 D10), built by the server in the player's language: every listed
 * achievement with its state. Hidden ones not earned come masked (their hint as description), secret ones not earned
 * only as a count.
 */
public record ClientboundAchievementsScreenPacket(int score, int earnedLevels, int secretsLeft, List<Entry> entries) implements CustomPacketPayload {
    public static final Type<ClientboundAchievementsScreenPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "achievements_screen"));

    /**
     * @param share     rarity of the shown level in 0..1, or -1 when it is not shown (too few players)
     * @param unlockedAt epoch millis of the shown level, 0 when not earned
     * @param progress  counter value toward {@code target}; {@code target} 0 means no bar
     */
    public record Entry(String id, String category, ItemStack icon, String tier, Component name, Component description, boolean earned,
                        boolean masked, boolean retired, long unlockedAt, long progress, long target, int points, float share) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.of(Entry::write, Entry::read);

        private static void write(RegistryFriendlyByteBuf buf, Entry e) {
            buf.writeUtf(e.id);
            buf.writeUtf(e.category);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, e.icon);
            buf.writeUtf(e.tier);
            ComponentSerialization.STREAM_CODEC.encode(buf, e.name);
            ComponentSerialization.STREAM_CODEC.encode(buf, e.description);
            buf.writeBoolean(e.earned);
            buf.writeBoolean(e.masked);
            buf.writeBoolean(e.retired);
            buf.writeVarLong(e.unlockedAt);
            buf.writeVarLong(e.progress);
            buf.writeVarLong(e.target);
            buf.writeVarInt(e.points);
            buf.writeFloat(e.share);
        }

        private static Entry read(RegistryFriendlyByteBuf buf) {
            return new Entry(buf.readUtf(), buf.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readUtf(),
                    ComponentSerialization.STREAM_CODEC.decode(buf), ComponentSerialization.STREAM_CODEC.decode(buf), buf.readBoolean(),
                    buf.readBoolean(), buf.readBoolean(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readVarInt(), buf.readFloat());
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundAchievementsScreenPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundAchievementsScreenPacket::score,
            ByteBufCodecs.VAR_INT, ClientboundAchievementsScreenPacket::earnedLevels,
            ByteBufCodecs.VAR_INT, ClientboundAchievementsScreenPacket::secretsLeft,
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(4096)), ClientboundAchievementsScreenPacket::entries,
            ClientboundAchievementsScreenPacket::new);

    public static void handle(ClientboundAchievementsScreenPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> AchievementClientHooks.screen(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
