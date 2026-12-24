package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerArgs;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.trigger.TriggerFields;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Whether an event matches a goal's trigger arguments (spec 024, the format of 023's {@code complete_when}),
 * through {@link TriggerArgs}. Conditions are checked separately by
 * {@link fr.thegostsniperfr.arffornia.trigger.Conditions}.
 */
public final class Criteria {
    private static final Set<String> RESERVED = Set.of("trigger", "count", "distinct_positions", "conditions");
    private static final String LOWER_BOUND = "min_";

    private Criteria() {
    }

    public static boolean matches(Goal goal, TriggerEvent event) {
        return goal.trigger().equals(event.trigger()) && TriggerArgs.matches(goal.criteria(), RESERVED, event.args());
    }

    /** What a counter adds for this event: the named field, or the event's amount. */
    public static long increment(Goal goal, TriggerEvent event) {
        return goal.countField().map(field -> event.args().get(field) instanceof Number n ? n.longValue() : 0L).orElse(event.amount());
    }

    /**
     * Why this mod cannot evaluate a criteria object, empty when it can. {@link #matches} skips what it does not know, so
     * a document from a newer website must pass here first: one it only half understands would be reached too easily.
     */
    public static Optional<String> unreadable(JsonObject criteria, long target) {
        if (!(criteria.get("trigger") instanceof JsonPrimitive name) || !name.isString()) {
            return Optional.of("no trigger");
        }
        TriggerFields.Trigger trigger = TriggerFields.PUBLISHED.get(name.getAsString());
        if (trigger == null) {
            return Optional.of("unknown trigger '" + name.getAsString() + "'");
        }
        for (Map.Entry<String, JsonElement> argument : criteria.entrySet()) {
            if (!RESERVED.contains(argument.getKey()) && !isArgument(argument.getKey(), argument.getValue(), trigger)) {
                return Optional.of("argument '" + argument.getKey() + "' does not fit '" + name.getAsString() + "'");
            }
        }
        if (target > AchievementState.MAX_POSITIONS && criteria.has("distinct_positions")) {
            return Optional.of("more places than the game remembers");
        }
        return counterError(criteria, trigger, target).or(() -> conditionError(criteria.get("conditions")));
    }

    private static boolean isArgument(String key, JsonElement value, TriggerFields.Trigger trigger) {
        if (!(value instanceof JsonPrimitive expected)) {
            return false;
        }
        TriggerFields.Kind kind = trigger.fields().get(key);
        if (kind == null) {
            return key.startsWith(LOWER_BOUND) && trigger.fields().get(key.substring(LOWER_BOUND.length())) == TriggerFields.Kind.NUMBER && expected.isNumber();
        }
        return switch (kind) {
            case TEXT -> expected.isString();
            case NUMBER -> expected.isNumber();
            case FLAG -> expected.isBoolean();
        };
    }

    private static Optional<String> counterError(JsonObject criteria, TriggerFields.Trigger trigger, long target) {
        JsonElement count = criteria.get("count");
        boolean counts = count instanceof JsonPrimitive primitive && (primitive.isBoolean() && primitive.getAsBoolean()
                || primitive.isString() && trigger.fields().get(primitive.getAsString()) == TriggerFields.Kind.NUMBER);
        if (count != null && !counts && !(count instanceof JsonPrimitive off && off.isBoolean())) {
            return Optional.of("'count' is true or a number field of the trigger");
        }
        if (counts && trigger.fields().get("value") == TriggerFields.Kind.NUMBER) {
            return Optional.of("the trigger gives a total, which 'count' would add up");
        }
        if (target > 1 && !counts && trigger.fields().get("value") != TriggerFields.Kind.NUMBER) {
            return Optional.of("a target of " + target + " is never reached without 'count'");
        }
        JsonElement distinct = criteria.get("distinct_positions");
        if (distinct != null && !(distinct instanceof JsonPrimitive flag && flag.isBoolean() && (!flag.getAsBoolean() || counts && trigger.positioned()))) {
            return Optional.of("'distinct_positions' needs 'count' and a trigger with a position");
        }
        return Optional.empty();
    }

    private static Optional<String> conditionError(JsonElement conditions) {
        if (conditions == null) {
            return Optional.empty();
        }
        if (!conditions.isJsonArray()) {
            return Optional.of("'conditions' is a list");
        }
        for (JsonElement condition : conditions.getAsJsonArray()) {
            Optional<String> error = Conditions.unreadable(condition);
            if (error.isPresent()) {
                return error;
            }
        }
        return Optional.empty();
    }
}
