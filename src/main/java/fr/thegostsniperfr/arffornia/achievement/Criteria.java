package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;
import java.util.Set;

/**
 * Whether an event matches an achievement's trigger arguments (spec 024, the format of 023's {@code complete_when}).
 * Every argument of the criteria must equal the event's field of the same name, with two shapes of their own:
 * {@code min_<field>} is a lower bound, and a boolean argument is only checked when it is {@code true}.
 * Conditions are checked separately by {@link Conditions}.
 */
public final class Criteria {
    private static final Set<String> RESERVED = Set.of("trigger", "count", "distinct_positions", "conditions");

    private Criteria() {
    }

    public static boolean matches(AchievementDef def, TriggerEvent event) {
        if (!def.trigger().equals(event.trigger())) {
            return false;
        }
        JsonObject criteria = def.criteria();
        for (Map.Entry<String, JsonElement> entry : criteria.entrySet()) {
            String key = entry.getKey();
            if (RESERVED.contains(key) || !entry.getValue().isJsonPrimitive()) {
                continue;
            }
            if (!argumentHolds(key, entry.getValue(), event.args())) {
                return false;
            }
        }
        return true;
    }

    private static boolean argumentHolds(String key, JsonElement expected, Map<String, Object> args) {
        if (key.startsWith("min_")) {
            Object actual = args.get(key.substring(4));
            return actual instanceof Number number && number.doubleValue() >= expected.getAsDouble();
        }
        if (expected.getAsJsonPrimitive().isBoolean()) {
            return !expected.getAsBoolean() || Boolean.TRUE.equals(args.get(key));
        }
        Object actual = args.get(key);
        if (actual == null) {
            return false;
        }
        if (expected.getAsJsonPrimitive().isNumber()) {
            return actual instanceof Number number && number.doubleValue() == expected.getAsDouble();
        }
        return expected.getAsString().equals(actual.toString());
    }

    /** What a counter adds for this event: the named field, or the event's amount. */
    public static long increment(AchievementDef def, TriggerEvent event) {
        return def.countField().map(field -> event.args().get(field) instanceof Number n ? n.longValue() : 0L).orElse(event.amount());
    }
}
