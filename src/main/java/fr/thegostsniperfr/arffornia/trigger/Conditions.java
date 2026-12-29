package fr.thegostsniperfr.arffornia.trigger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.google.gson.JsonPrimitive;

/**
 * The typed conditions of spec 023, shared with the achievements of 024. At runtime an unknown condition never holds:
 * an older mod must not unlock what it cannot check. Tutorials refuse it at load with {@link #validate}.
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

        /** Items in the player's inventory matching an id or a {@code #tag}. */
        default int itemCount(String item) {
            return 0;
        }

        /** The status of a tutorial for the player, {@code not_started} when unknown. */
        default String tutorialStatus(String tutorialId) {
            return "not_started";
        }

        /** The player holds every ingredient of the crafting-table recipe that makes {@code item}. */
        default boolean hasIngredients(String item) {
            return false;
        }

        /** What a tutorial milestone asks for is in the player's hands or already in the plot's Space Elevator. */
        default boolean hasDelivery(String milestoneKey) {
            return false;
        }

        /** A share of everything the tutorial step put in its container was taken out. */
        default boolean hasTakenStock() {
            return false;
        }

        /** The milestone is the team's target now. */
        default boolean hasTarget(String milestoneKey) {
            return false;
        }

        /** The team's progression completed a milestone. */
        default boolean teamHasMilestone(String milestoneKey) {
            return false;
        }

        /** The team placed a block (a Space Elevator) somewhere in the world, built at least to {@code minPhase}. */
        default boolean teamHasBlock(String block, int minPhase) {
            return false;
        }
    }

    /** Each condition type and its required arguments. */
    static final Map<String, Set<String>> REQUIRED = Map.ofEntries(
            Map.entry("all", Set.of("conditions")),
            Map.entry("any", Set.of("conditions")),
            Map.entry("not", Set.of()),
            Map.entry("time_of_day", Set.of("from", "to")),
            Map.entry("dimension", Set.of("dimension")),
            Map.entry("block_nearby", Set.of("block")),
            Map.entry("in_team", Set.of()),
            Map.entry("stage_at_least", Set.of("n")),
            Map.entry("permission", Set.of("node")),
            Map.entry("first_on_server", Set.of()),
            Map.entry("has_item", Set.of("item")),
            Map.entry("has_ingredients", Set.of("item")),
            Map.entry("has_delivery", Set.of("milestone")),
            Map.entry("has_target", Set.of("milestone")),
            Map.entry("stock_taken", Set.of()),
            Map.entry("tutorial_status", Set.of("id", "status")),
            Map.entry("team_has", Set.of()));

    private Conditions() {
    }

    public static boolean all(JsonArray conditions, String subjectId, Context context) {
        for (JsonElement condition : conditions) {
            if (!holds(condition.getAsJsonObject(), subjectId, context)) {
                return false;
            }
        }
        return true;
    }

    /** {@code subjectId} is the achievement or tutorial the condition belongs to. */
    public static boolean holds(JsonObject condition, String subjectId, Context context) {
        String type = condition.has("type") ? condition.get("type").getAsString() : "";
        return switch (type) {
            case "all" -> all(list(condition), subjectId, context);
            case "any" -> {
                for (JsonElement nested : list(condition)) {
                    if (holds(nested.getAsJsonObject(), subjectId, context)) {
                        yield true;
                    }
                }
                yield false;
            }
            case "not" -> !all(list(condition), subjectId, context);
            case "time_of_day" -> inRange(Math.floorMod(context.dayTime(), 24000L), condition.get("from").getAsLong(), condition.get("to").getAsLong());
            case "dimension" -> context.dimension().equals(condition.get("dimension").getAsString());
            case "block_nearby" -> context.blockNearby(condition.get("block").getAsString(),
                    condition.has("radius") ? condition.get("radius").getAsInt() : 1,
                    condition.has("below") && condition.get("below").getAsBoolean());
            case "in_team" -> context.inTeam();
            case "stage_at_least" -> context.stage() >= condition.get("n").getAsInt();
            case "permission" -> context.hasPermission(condition.get("node").getAsString());
            case "first_on_server" -> context.firstOnServer(subjectId);
            case "has_item" -> context.itemCount(condition.get("item").getAsString()) >= (condition.has("count") ? condition.get("count").getAsInt() : 1);
            case "has_ingredients" -> context.hasIngredients(condition.get("item").getAsString());
            case "has_delivery" -> context.hasDelivery(condition.get("milestone").getAsString());
            case "stock_taken" -> context.hasTakenStock();
            case "has_target" -> context.hasTarget(condition.get("milestone").getAsString());
            case "tutorial_status" -> context.tutorialStatus(condition.get("id").getAsString()).equals(condition.get("status").getAsString());
            case "team_has" -> condition.has("milestone")
                    ? context.teamHasMilestone(condition.get("milestone").getAsString())
                    : condition.has("block") && context.teamHasBlock(condition.get("block").getAsString(),
                            condition.has("min_phase") ? condition.get("min_phase").getAsInt() : 0);
            default -> false;
        };
    }

    /** Why a condition (and those nested in it) cannot be evaluated, or empty when it is well formed. */
    public static Optional<String> validate(JsonElement element) {
        if (!element.isJsonObject()) {
            return Optional.of("a condition is an object");
        }
        JsonObject condition = element.getAsJsonObject();
        if (!condition.has("type") || !condition.get("type").isJsonPrimitive()) {
            return Optional.of("a condition needs a type");
        }
        String type = condition.get("type").getAsString();
        Set<String> required = REQUIRED.get(type);
        if (required == null) {
            return Optional.of("unknown condition type '" + type + "'");
        }
        for (String argument : required) {
            if (!condition.has(argument)) {
                return Optional.of("condition '" + type + "' needs '" + argument + "'");
            }
        }
        if ("team_has".equals(type) && condition.has("milestone") == condition.has("block")) {
            return Optional.of("condition 'team_has' needs exactly one of 'milestone' or 'block'");
        }
        if ("team_has".equals(type) && condition.has("min_phase") && !condition.has("block")) {
            return Optional.of("condition 'team_has' takes 'min_phase' only with 'block'");
        }
        if ("has_ingredients".equals(type) && !(condition.get("item") instanceof JsonPrimitive item && item.getAsString().matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+"))) {
            return Optional.of("condition 'has_ingredients' needs one item id");
        }
        if ("tutorial_status".equals(type) && !STATUSES.contains(condition.get("status").getAsString())) {
            return Optional.of("condition 'tutorial_status' has an unknown status '" + condition.get("status").getAsString() + "'");
        }
        if (Set.of("all", "any", "not").contains(type)) {
            for (JsonElement nested : list(condition)) {
                Optional<String> error = validate(nested);
                if (error.isPresent()) {
                    return Optional.of(type + ": " + error.get());
                }
            }
        }
        return Optional.empty();
    }

    /** {@link #validate}, and its arguments have the types {@link #holds} reads: evaluating it never throws. */
    public static Optional<String> unreadable(JsonElement element) {
        Optional<String> error;
        try {
            error = validate(element);
        } catch (RuntimeException e) {
            return Optional.of("a malformed condition");
        }
        if (error.isPresent()) {
            return error;
        }
        JsonObject condition = element.getAsJsonObject();
        String type = condition.get("type").getAsString();
        if (Set.of("all", "any", "not").contains(type)) {
            for (JsonElement nested : list(condition)) {
                Optional<String> inner = unreadable(nested);
                if (inner.isPresent()) {
                    return inner;
                }
            }
            return Optional.empty();
        }
        try {
            holds(condition, "", NOWHERE);
            return Optional.empty();
        } catch (RuntimeException e) {
            return Optional.of("condition '" + type + "' has an argument of the wrong type");
        }
    }

    /** Asked only to read a condition's arguments. */
    private static final Context NOWHERE = new Context() {
        @Override
        public long dayTime() {
            return 0;
        }

        @Override
        public String dimension() {
            return "";
        }

        @Override
        public boolean blockNearby(String block, int radius, boolean below) {
            return false;
        }

        @Override
        public boolean inTeam() {
            return false;
        }

        @Override
        public int stage() {
            return 1;
        }

        @Override
        public boolean hasPermission(String node) {
            return false;
        }

        @Override
        public boolean firstOnServer(String achievementId) {
            return false;
        }
    };

    private static final Set<String> STATUSES = Set.of("not_started", "in_progress", "paused", "completed", "skipped");

    /** A range that may wrap past midnight (from 22000 to 2000). */
    public static boolean inRange(long time, long from, long to) {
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
