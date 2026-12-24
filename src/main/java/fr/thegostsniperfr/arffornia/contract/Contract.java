package fr.thegostsniperfr.arffornia.contract;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.thegostsniperfr.arffornia.achievement.AchievementDef;
import fr.thegostsniperfr.arffornia.achievement.Criteria;
import fr.thegostsniperfr.arffornia.achievement.Goal;
import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.paths.QuestDef;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The contract of the week as the website serves it (spec 033): every {@code target} matching events of one player make
 * one share. {@code delivered} shares are in, {@code lifted} of them are locked in by the evenings,
 * and one player counts for {@code shareMax} at most.
 */
public record Contract(long number, JsonObject criteria, long target, String icon, Map<String, String> task, int goal, int delivered, int lifted, int shareMax,
                       boolean completed, boolean goalCovered) implements Goal {
    /** What one player does by hand, and the argument that names it. The other triggers can be farmed for a whole team or with one item. */
    private static final Map<String, String> COUNTED = Map.of("item_crafted", "item", "entity_killed", "entity");

    /** Throws with the reason when this mod cannot count the contract. */
    public static Contract parse(JsonObject json) {
        JsonObject criteria = json.getAsJsonObject("criteria");
        long target = json.get("target").getAsLong();
        if (target < 1) {
            throw new IllegalArgumentException("a target is at least 1");
        }
        Optional<String> unreadable = Criteria.unreadable(criteria, target);
        if (unreadable.isPresent()) {
            throw new IllegalArgumentException(unreadable.get());
        }
        String argument = COUNTED.get(criteria.get("trigger").getAsString());
        if (argument == null || !criteria.has(argument)) {
            throw new IllegalArgumentException("only a named item crafted or a named creature defeated makes a share");
        }
        if (!(criteria.get("count") instanceof JsonPrimitive count && count.isBoolean() && count.getAsBoolean())) {
            throw new IllegalArgumentException("a contract counts the amount of each event");
        }
        return new Contract(json.get("id").getAsLong(), criteria, target, json.get("icon").getAsString(), QuestDef.texts(json.getAsJsonObject("task")),
                json.get("goal").getAsInt(), json.get("delivered").getAsInt(), json.get("lifted").getAsInt(),
                json.has("share_max") && !json.get("share_max").isJsonNull() ? json.get("share_max").getAsInt() : Integer.MAX_VALUE,
                "completed".equals(json.get("status").getAsString()), json.get("goal_covered").getAsBoolean());
    }

    @Override
    public String id() {
        return "contract/" + number;
    }

    @Override
    public List<AchievementDef.Level> levels() {
        return List.of(new AchievementDef.Level(1, Tier.BRONZE, target, "none"));
    }
}
