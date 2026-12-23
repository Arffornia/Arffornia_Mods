package fr.thegostsniperfr.arffornia.screen;

import com.google.gson.Gson;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the goal tab of an open Space Elevator shows.
 *
 * @param detailsJson the targeted milestone, empty unless {@code kind} is {@link Kind#TARGET}
 * @param next        what the team can target now, empty unless {@code kind} is {@link Kind#CHOOSE}
 */
public record ElevatorGoal(Kind kind, String detailsJson, List<Next> next) {
    public static final int MAX_NEXT = 3;
    private static final Gson GSON = new Gson();

    public enum Kind {
        TARGET,
        CHOOSE,
        /** In a tour room without a target: the tour's panel says what to do. */
        TOUR,
        /** The team has a target but the website did not describe it. */
        UNAVAILABLE
    }

    /** @param icon item id, empty when the milestone has none */
    public record Next(String key, String name, String icon) {
        static final StreamCodec<ByteBuf, Next> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Next::key,
                ByteBufCodecs.STRING_UTF8, Next::name,
                ByteBufCodecs.STRING_UTF8, Next::icon,
                Next::new);
    }

    public static final StreamCodec<ByteBuf, ElevatorGoal> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(id -> Kind.values()[id], Kind::ordinal), ElevatorGoal::kind,
            ByteBufCodecs.STRING_UTF8, ElevatorGoal::detailsJson,
            Next.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_NEXT)), ElevatorGoal::next,
            ElevatorGoal::new);

    public static ElevatorGoal target(@Nullable ArfforniaApiDtos.MilestoneDetails details) {
        return details == null ? new ElevatorGoal(Kind.UNAVAILABLE, "", List.of()) : new ElevatorGoal(Kind.TARGET, GSON.toJson(details), List.of());
    }

    public static ElevatorGoal choose(List<Next> next) {
        return new ElevatorGoal(Kind.CHOOSE, "", List.copyOf(next));
    }

    public static ElevatorGoal tour() {
        return new ElevatorGoal(Kind.TOUR, "", List.of());
    }

    @Nullable
    public ArfforniaApiDtos.MilestoneDetails details() {
        return detailsJson.isEmpty() ? null : GSON.fromJson(detailsJson, ArfforniaApiDtos.MilestoneDetails.class);
    }
}
