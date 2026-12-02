package fr.thegostsniperfr.arffornia.trigger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;
import java.util.Set;

/**
 * Whether an event's fields match the arguments written next to a trigger (spec 023 {@code complete_when}, spec 024
 * {@code criteria}). Every argument must equal the event's field of the same name, with two shapes of their own:
 * {@code min_<field>} is a lower bound, and a boolean argument is only checked when it is {@code true}.
 */
public final class TriggerArgs {
    private TriggerArgs() {
    }

    /** {@code reserved} keys are not arguments (the trigger name, counters, conditions). */
    public static boolean matches(JsonObject arguments, Set<String> reserved, Map<String, Object> eventArgs) {
        for (Map.Entry<String, JsonElement> entry : arguments.entrySet()) {
            String key = entry.getKey();
            if (reserved.contains(key) || !entry.getValue().isJsonPrimitive()) {
                continue;
            }
            if (!argumentHolds(key, entry.getValue(), eventArgs)) {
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
}
