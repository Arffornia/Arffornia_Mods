package fr.thegostsniperfr.arffornia.screen;

import com.google.gson.Gson;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the goal tab of an open Space Elevator shows.
 *
 * @param detailsJson the targeted milestone, empty unless {@code kind} is {@link Kind#TARGET}
 * @param next        what the team can target now instead, or at all when it has no goal
 */
public record ElevatorGoal(Kind kind, String detailsJson, List<Next> next) {
    public static final int MAX_NEXT = 8;
    private static final int MAX_UNLOCKS = 256, MAX_DELIVER = 64;
    private static final Gson GSON = new Gson();

    public enum Kind {
        TARGET,
        CHOOSE,
        /** In a tour room without a target: the tour's panel says what to do. */
        TOUR,
        /** The team has a target but the website did not describe it. */
        UNAVAILABLE
    }

    /**
     * @param icon    item id, empty when the milestone has none
     * @param unlocks ids of the items it unlocks
     * @param deliver how many of each item id it asks for
     */
    public record Next(String key, String name, String icon, List<String> unlocks, Map<String, Integer> deliver) {
        static final StreamCodec<ByteBuf, Next> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Next::key,
                ByteBufCodecs.STRING_UTF8, Next::name,
                ByteBufCodecs.STRING_UTF8, Next::icon,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(MAX_UNLOCKS)), Next::unlocks,
                ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT, MAX_DELIVER), Next::deliver,
                Next::new);

        public Next {
            unlocks = unlocks.stream().limit(MAX_UNLOCKS).toList();
        }
    }

    public static final StreamCodec<ByteBuf, ElevatorGoal> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(id -> Kind.values()[id], Kind::ordinal), ElevatorGoal::kind,
            ByteBufCodecs.STRING_UTF8, ElevatorGoal::detailsJson,
            Next.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_NEXT)), ElevatorGoal::next,
            ElevatorGoal::new);

    public static ElevatorGoal target(@Nullable ArfforniaApiDtos.MilestoneDetails details) {
        return target(details, List.of());
    }

    public static ElevatorGoal target(@Nullable ArfforniaApiDtos.MilestoneDetails details, List<Next> others) {
        return details == null ? new ElevatorGoal(Kind.UNAVAILABLE, "", List.copyOf(others)) : new ElevatorGoal(Kind.TARGET, GSON.toJson(details), List.copyOf(others));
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
