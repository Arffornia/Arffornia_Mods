package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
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

import java.util.List;
import java.util.Optional;

/**
 * The four paths, where the player stands on theirs, and what became of their choice; {@code active} is empty without a
 * path, {@code contract} when none is running.
 */
public record ClientboundPathsPacket(Status status, String active, List<Offer> offers, Optional<Standing> standing,
                                     Optional<Contract> contract) implements CustomPacketPayload {
    public static final Type<ClientboundPathsPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "paths"));

    /** {@code CHOSEN}: a path picked for the first time, its kit waits; {@code RETURNED}: back on a path already started. */
    public enum Status {
        OPEN, CHOSEN, RETURNED, TOO_SOON, UNAVAILABLE;

        static final StreamCodec<ByteBuf, Status> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Status::ordinal);
    }

    /** {@code started}: the player was on it before and had its kit. {@code titles}: the name of each level, the first one given with the kit. Both lists are empty while the website is silent. */
    public record Offer(String path, boolean started, List<ItemStack> kit, List<Component> titles) {
        static final StreamCodec<RegistryFriendlyByteBuf, Offer> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Offer::path,
                ByteBufCodecs.BOOL, Offer::started,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), Offer::kit,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Offer::titles,
                Offer::new);
    }

    /** {@code level} is 0 while the website has not said it, {@code nextLevelXp} is 0 at the last level, {@code switchInSeconds} 0 when another path can be picked now. */
    public record Standing(Component title, int level, int xp, int nextLevelXp, int switchInSeconds, List<Quest> quests) {
        static final StreamCodec<RegistryFriendlyByteBuf, Standing> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Standing::title,
                ByteBufCodecs.VAR_INT, Standing::level,
                ByteBufCodecs.VAR_INT, Standing::xp,
                ByteBufCodecs.VAR_INT, Standing::nextLevelXp,
                ByteBufCodecs.VAR_INT, Standing::switchInSeconds,
                Quest.STREAM_CODEC.apply(ByteBufCodecs.list()), Standing::quests,
                Standing::new);
    }

    public record Gain(int xp, int arffs) {
        static final StreamCodec<ByteBuf, Gain> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Gain::xp, ByteBufCodecs.VAR_INT, Gain::arffs, Gain::new);
    }

    public record Quest(ItemStack icon, Component name, Component description, int progress, int target, Gain gain) {
        static final StreamCodec<RegistryFriendlyByteBuf, Quest> STREAM_CODEC = StreamCodec.composite(
                ItemStack.OPTIONAL_STREAM_CODEC, Quest::icon,
                ComponentSerialization.STREAM_CODEC, Quest::name,
                ComponentSerialization.STREAM_CODEC, Quest::description,
                ByteBufCodecs.VAR_INT, Quest::progress,
                ByteBufCodecs.VAR_INT, Quest::target,
                Gain.STREAM_CODEC, Quest::gain,
                Quest::new);
    }

    /** The contract of the week. {@code progress} equals {@code target} when the player has nothing left to do. */
    public record Contract(ItemStack icon, Component task, int progress, int target, int delivered, int goal) {
        static final StreamCodec<RegistryFriendlyByteBuf, Contract> STREAM_CODEC = StreamCodec.composite(
                ItemStack.OPTIONAL_STREAM_CODEC, Contract::icon,
                ComponentSerialization.STREAM_CODEC, Contract::task,
                ByteBufCodecs.VAR_INT, Contract::progress,
                ByteBufCodecs.VAR_INT, Contract::target,
                ByteBufCodecs.VAR_INT, Contract::delivered,
                ByteBufCodecs.VAR_INT, Contract::goal,
                Contract::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundPathsPacket> STREAM_CODEC = StreamCodec.composite(
            Status.STREAM_CODEC, ClientboundPathsPacket::status,
            ByteBufCodecs.STRING_UTF8, ClientboundPathsPacket::active,
            Offer.STREAM_CODEC.apply(ByteBufCodecs.list()), ClientboundPathsPacket::offers,
            ByteBufCodecs.optional(Standing.STREAM_CODEC), ClientboundPathsPacket::standing,
            ByteBufCodecs.optional(Contract.STREAM_CODEC), ClientboundPathsPacket::contract,
            ClientboundPathsPacket::new);

    public static void handle(ClientboundPathsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().paths(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
