package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Optional;

/**
 * The goals of the tutorial plot the player is in, for the progression page: the plot has its own progression and
 * quantities (spec 023 D2), which the website does not know. Empty for a player who is in no plot.
 */
public record ClientboundTourGoalsPacket(Optional<Tour> tour) implements CustomPacketPayload {
    public record Cost(String item, int count) {
        static final StreamCodec<RegistryFriendlyByteBuf, Cost> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Cost::item, ByteBufCodecs.VAR_INT, Cost::count, Cost::new);
    }

    public record Goal(String key, List<Cost> deliver, List<String> unlocks) {
        static final StreamCodec<RegistryFriendlyByteBuf, Goal> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Goal::key, Cost.STREAM_CODEC.apply(ByteBufCodecs.list()), Goal::deliver,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Goal::unlocks, Goal::new);
    }

    public record Tour(Optional<String> target, List<String> delivered, List<Goal> goals) {
        static final StreamCodec<RegistryFriendlyByteBuf, Tour> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8), Tour::target, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Tour::delivered,
                Goal.STREAM_CODEC.apply(ByteBufCodecs.list()), Tour::goals, Tour::new);
    }

    public static final Type<ClientboundTourGoalsPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tour_goals"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundTourGoalsPacket> STREAM_CODEC =
            ByteBufCodecs.optional(Tour.STREAM_CODEC).map(ClientboundTourGoalsPacket::new, ClientboundTourGoalsPacket::tour);

    public static void handle(final ClientboundTourGoalsPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> SyncedProgressionState.setTour(packet.tour()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
