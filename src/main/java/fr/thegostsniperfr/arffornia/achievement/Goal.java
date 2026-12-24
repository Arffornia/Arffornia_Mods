package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Optional;

/** Something a player reaches by doing what its {@code criteria} says: an achievement (spec 024) or a path quest (spec 027). */
public interface Goal {
    String id();

    /** The whole {@code criteria} object: {@code trigger}, its arguments, {@code count}, {@code conditions}. */
    JsonObject criteria();

    List<AchievementDef.Level> levels();

    default String trigger() {
        return criteria().has("trigger") ? criteria().get("trigger").getAsString() : "";
    }

    /** {@code count: true} counts each firing; {@code count: "<field>"} sums that field of the event. */
    default boolean isCounter() {
        JsonElement count = criteria().get("count");
        return count != null && count.isJsonPrimitive() && (count.getAsJsonPrimitive().isString() || count.getAsBoolean());
    }

    default Optional<String> countField() {
        JsonElement count = criteria().get("count");
        return count != null && count.isJsonPrimitive() && count.getAsJsonPrimitive().isString() ? Optional.of(count.getAsString()) : Optional.empty();
    }

    default boolean distinctPositions() {
        return criteria().has("distinct_positions") && criteria().get("distinct_positions").getAsBoolean();
    }

    default JsonArray conditions() {
        return criteria().has("conditions") && criteria().get("conditions").isJsonArray() ? criteria().getAsJsonArray("conditions") : new JsonArray();
    }
}
