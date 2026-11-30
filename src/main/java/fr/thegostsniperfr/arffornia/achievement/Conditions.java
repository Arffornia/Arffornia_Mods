package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The conditions of spec 023 and 024 that make sense in the real world. An unknown condition never holds: the
 * website lint refuses it, and an older mod must not unlock what it cannot check.
 */
public final class Conditions {
    /** What a condition can ask about the player and the world where the event happened. */
    public interface Context {
        long dayTime();

        String dimension();

        boolean blockNearby(String block, int radius, boolean below);

        boolean inTeam();

        int stage();

        boolean hasPermission(String node);

        /** True when no other team (or player, solo) earned this achievement on this server before. */
        boolean firstOnServer(String achievementId);
    }

    private Conditions() {
    }

    public static boolean all(JsonArray conditions, AchievementDef def, Context context) {
        for (JsonElement condition : conditions) {
            if (!holds(condition.getAsJsonObject(), def, context)) {
                return false;
            }
        }
        return true;
    }

    public static boolean holds(JsonObject condition, AchievementDef def, Context context) {
        String type = condition.has("type") ? condition.get("type").getAsString() : "";
        return switch (type) {
            case "all" -> all(list(condition), def, context);
            case "any" -> {
                for (JsonElement nested : list(condition)) {
                    if (holds(nested.getAsJsonObject(), def, context)) {
                        yield true;
                    }
                }
                yield false;
            }
            case "not" -> !all(list(condition), def, context);
            case "time_of_day" -> inRange(Math.floorMod(context.dayTime(), 24000L), condition.get("from").getAsLong(), condition.get("to").getAsLong());
            case "dimension" -> context.dimension().equals(condition.get("dimension").getAsString());
            case "block_nearby" -> context.blockNearby(condition.get("block").getAsString(),
                    condition.has("radius") ? condition.get("radius").getAsInt() : 1,
                    condition.has("below") && condition.get("below").getAsBoolean());
            case "in_team" -> context.inTeam();
            case "stage_at_least" -> context.stage() >= condition.get("n").getAsInt();
            case "permission" -> context.hasPermission(condition.get("node").getAsString());
            case "first_on_server" -> context.firstOnServer(def.id());
            default -> false;
        };
    }

    /** A range that may wrap past midnight (from 22000 to 2000). */
    static boolean inRange(long time, long from, long to) {
        return from <= to ? time >= from && time <= to : time >= from || time <= to;
    }

    private static JsonArray list(JsonObject condition) {
        JsonElement nested = condition.has("conditions") ? condition.get("conditions") : condition.get("condition");
        if (nested == null) {
            return new JsonArray();
        }
        if (nested.isJsonArray()) {
            return nested.getAsJsonArray();
        }
        JsonArray single = new JsonArray();
        single.add(nested);
        return single;
    }
}
