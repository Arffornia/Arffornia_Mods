package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates a tutorial file against the schema of spec 023 ({@code docs/specs/023-tutorials/tutorial.schema.json}) and
 * the types of {@link TutorialFormat}. The first error is thrown with the path of the field.
 */
public final class TutorialParser {
    private static final Set<String> TOP = Set.of("$schema", "format", "id", "version", "title", "minutes", "space", "requires", "rewards", "steps", "preview");
    private static final Set<String> STEP = Set.of("id", "objective", "hint", "checkpoint", "category", "priority", "on_enter", "complete_when",
            "on_complete", "solution", "skip_if");
    private static final Pattern STEP_ID = Pattern.compile("^[a-z0-9_]{1,48}$");
    private static final Pattern CATEGORY = Pattern.compile("^[a-z0-9_]{1,32}$");
    private static final int MAX_STEPS = 64;
    private static final int MAX_PARTY = 16;
    private static final int MAX_TOUR_SHOTS = 8;
    private static final double MAX_TOUR_SECONDS = 40;

    private TutorialParser() {
    }

    public static TutorialDef parse(ResourceLocation id, JsonElement root) throws TutorialFormatException {
        JsonObject json = object(root, "");
        onlyKeys(json, TOP, "");
        String format = string(json, "format", "");
        if (!TutorialDef.FORMAT.equals(format)) {
            throw new TutorialFormatException("format: expected '" + TutorialDef.FORMAT + "', got '" + format + "'");
        }
        String declared = string(json, "id", "");
        if (!id.toString().equals(declared)) {
            throw new TutorialFormatException("id: '" + declared + "' does not match the file, which defines '" + id + "'");
        }
        int version = integer(json, "version", "", 1, Integer.MAX_VALUE);
        TutorialText title = text(required(json, "title", ""), "title");
        double minutes = number(json, "minutes", "");
        if (minutes <= 0 || minutes > 120) {
            throw new TutorialFormatException("minutes: between 0 and 120");
        }
        TutorialSpace space = space(object(required(json, "space", ""), "space"));
        JsonArray requires = json.has("requires") ? conditions(json.get("requires"), "requires") : new JsonArray();
        List<RewardEntry> rewards = rewards(json);
        if (!rewards.isEmpty() && space.type() == TutorialSpace.Type.TIPS) {
            throw new TutorialFormatException("rewards: a tips tutorial has no end, so it cannot carry rewards");
        }
        JsonArray stepsJson = array(required(json, "steps", ""), "steps");
        if (stepsJson.isEmpty() || stepsJson.size() > MAX_STEPS) {
            throw new TutorialFormatException("steps: between 1 and " + MAX_STEPS + " steps");
        }
        List<TutorialStep> steps = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < stepsJson.size(); i++) {
            TutorialStep step = step(object(stepsJson.get(i), "steps[" + i + "]"), "steps[" + i + "]", space);
            if (!ids.add(step.id())) {
                throw new TutorialFormatException("steps[" + i + "].id: '" + step.id() + "' is used twice");
            }
            steps.add(step);
        }
        if (!rewards.isEmpty()) {
            TutorialStep last = steps.getLast();
            if (TutorialFormat.TRIGGERS.get(last.completeWhen().trigger()).source() == TutorialFormat.Source.CLIENT) {
                throw new TutorialFormatException("steps[" + (steps.size() - 1) + "].complete_when: the last step of a tutorial with rewards "
                        + "cannot be completed by a client report");
            }
        }
        return new TutorialDef(id, version, title, minutes, space, requires, List.copyOf(rewards), List.copyOf(steps), preview(json, space));
    }

    @Nullable
    private static TutorialAction preview(JsonObject json, TutorialSpace space) throws TutorialFormatException {
        if (!json.has("preview")) {
            return null;
        }
        if (!space.isInstanced()) {
            throw new TutorialFormatException("preview: only an instanced tutorial has a plot to film");
        }
        JsonObject args = object(json.get("preview"), "preview");
        onlyKeys(args, Set.of("shots"), "preview");
        cameraTour(required(args, "shots", "preview"), "preview.shots");
        return new TutorialAction("camera_tour", args);
    }

    private static TutorialSpace space(JsonObject json) throws TutorialFormatException {
        onlyKeys(json, Set.of("type", "template", "party_max"), "space");
        String type = string(json, "type", "space");
        return switch (type) {
            case "instanced" -> {
                ResourceLocation template = resource(string(json, "template", "space"), "space.template");
                int partyMax = json.has("party_max") ? integer(json, "party_max", "space", 1, MAX_PARTY) : TutorialSpace.DEFAULT_PARTY_MAX;
                yield new TutorialSpace(TutorialSpace.Type.INSTANCED, template, partyMax);
            }
            case "world", "tips" -> {
                if (json.has("template") || json.has("party_max")) {
                    throw new TutorialFormatException("space: 'template' and 'party_max' are only for an instanced tutorial");
                }
                yield new TutorialSpace("world".equals(type) ? TutorialSpace.Type.WORLD : TutorialSpace.Type.TIPS, null, 1);
            }
            default -> throw new TutorialFormatException("space.type: expected instanced, world or tips, got '" + type + "'");
        };
    }

    private static List<RewardEntry> rewards(JsonObject json) throws TutorialFormatException {
        List<RewardEntry> rewards = new ArrayList<>();
        if (!json.has("rewards")) {
            return rewards;
        }
        JsonArray array = array(json.get("rewards"), "rewards");
        for (int i = 0; i < array.size(); i++) {
            RewardEntry entry = RewardEntry.parse(array.get(i));
            if (entry instanceof RewardEntry.Unsupported unsupported) {
                throw new TutorialFormatException("rewards[" + i + "]: " + unsupported.type() + ": " + unsupported.reason());
            }
            if (entry instanceof RewardEntry.AppliedByWebsite applied) {
                throw new TutorialFormatException("rewards[" + i + "]: " + applied.type() + ": only the website gives it");
            }
            rewards.add(entry);
        }
        return rewards;
    }

    private static TutorialStep step(JsonObject json, String path, TutorialSpace space) throws TutorialFormatException {
        onlyKeys(json, STEP, path);
        String id = string(json, "id", path);
        if (!STEP_ID.matcher(id).matches()) {
            throw new TutorialFormatException(path + ".id: lower case letters, digits and _ only, got '" + id + "'");
        }
        TutorialText objective = text(required(json, "objective", path), path + ".objective");
        TutorialText hint = json.has("hint") ? text(json.get("hint"), path + ".hint") : null;
        boolean checkpoint = !json.has("checkpoint") || bool(json, "checkpoint", path);
        boolean tips = space.type() == TutorialSpace.Type.TIPS;
        String category = "";
        if (json.has("category")) {
            category = string(json, "category", path);
            if (!CATEGORY.matcher(category).matches()) {
                throw new TutorialFormatException(path + ".category: lower case letters, digits and _ only");
            }
        } else if (tips) {
            throw new TutorialFormatException(path + ".category: required in a tips tutorial");
        }
        TutorialStep.Priority priority = TutorialStep.Priority.NORMAL;
        if (json.has("priority")) {
            String value = string(json, "priority", path);
            priority = switch (value) {
                case "high" -> TutorialStep.Priority.HIGH;
                case "normal" -> TutorialStep.Priority.NORMAL;
                default -> throw new TutorialFormatException(path + ".priority: expected high or normal, got '" + value + "'");
            };
        }
        List<TutorialAction> onEnter = actions(json, "on_enter", path, space);
        CompleteWhen completeWhen = completeWhen(object(required(json, "complete_when", path), path + ".complete_when"), path + ".complete_when", space);
        List<TutorialAction> onComplete = actions(json, "on_complete", path, space);
        if (TutorialFormat.TRIGGERS.get(completeWhen.trigger()).source() == TutorialFormat.Source.CLIENT
                && onComplete.stream().anyMatch(a -> "give".equals(a.type()) || "stock".equals(a.type()))) {
            throw new TutorialFormatException(path + ".on_complete: a step completed by a client report cannot give items");
        }
        List<TutorialAction> solution = solution(array(required(json, "solution", path), path + ".solution"), path + ".solution");
        JsonArray skipIf = json.has("skip_if") ? conditions(json.get("skip_if"), path + ".skip_if") : new JsonArray();
        return new TutorialStep(id, objective, hint, checkpoint, category, priority, onEnter, completeWhen, onComplete, solution, skipIf);
    }

    private static CompleteWhen completeWhen(JsonObject json, String path, TutorialSpace space) throws TutorialFormatException {
        String trigger = string(json, "trigger", path);
        TutorialFormat.Trigger type = TutorialFormat.TRIGGERS.get(trigger);
        if (type == null) {
            throw new TutorialFormatException(path + ".trigger: unknown trigger '" + trigger + "'");
        }
        JsonObject args = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            String key = entry.getKey();
            if (key.equals("trigger") || key.equals("conditions")) {
                continue;
            }
            if (!type.args().allows(key)) {
                throw new TutorialFormatException(path + "." + key + ": trigger '" + trigger + "' has no argument '" + key + "'");
            }
            args.add(key, entry.getValue());
        }
        for (String key : type.args().required()) {
            if (!args.has(key)) {
                throw new TutorialFormatException(path + "." + key + ": required by trigger '" + trigger + "'");
            }
        }
        for (String key : List.of("block", "item", "machine", "multiblock", "milestone", "screen")) {
            if (args.has(key)) {
                String value = primitiveString(args.get(key), path + "." + key);
                if (CompleteWhen.TAGGABLE.contains(key) && value.startsWith("#")) {
                    resource(value.substring(1), path + "." + key);
                } else if (!"milestone".equals(key) && !"screen".equals(key)) {
                    resource(value, path + "." + key);
                }
            }
        }
        for (String key : List.of("count", "seconds", "stage")) {
            if (args.has(key)) {
                double value = primitiveNumber(args.get(key), path + "." + key);
                if (value < 0 || value > 3600) {
                    throw new TutorialFormatException(path + "." + key + ": between 0 and 3600");
                }
            }
        }
        if (args.has("area")) {
            area(args.get("area"), path + ".area", space);
        }
        if (args.has("pos")) {
            if (!space.isInstanced() || !args.has("block")) {
                throw new TutorialFormatException(path + ".pos: only in a tutorial plot, with the 'block' to place there");
            }
            if (args.get("block").getAsString().startsWith("#")) {
                throw new TutorialFormatException(path + ".pos: needs one block, not a tag");
            }
            position(args.get("pos"), path + ".pos");
        }
        JsonArray conditions = json.has("conditions") ? conditions(json.get("conditions"), path + ".conditions") : new JsonArray();
        return new CompleteWhen(trigger, args, conditions);
    }

    private static void area(JsonElement element, String path, TutorialSpace space) throws TutorialFormatException {
        JsonObject area = object(element, path);
        onlyKeys(area, Set.of("from", "to", "relative"), path);
        position(required(area, "from", path), path + ".from");
        position(required(area, "to", path), path + ".to");
        boolean relative = !area.has("relative") || bool(area, "relative", path);
        if (relative && !space.isInstanced()) {
            throw new TutorialFormatException(path + ".relative: an area outside a plot is absolute, set \"relative\": false");
        }
    }

    private static void position(JsonElement element, String path) throws TutorialFormatException {
        JsonArray array = array(element, path);
        if (array.size() != 3) {
            throw new TutorialFormatException(path + ": a position is [x, y, z]");
        }
        for (int i = 0; i < 3; i++) {
            double value = primitiveNumber(array.get(i), path + "[" + i + "]");
            if (Math.abs(value) > 30_000_000) {
                throw new TutorialFormatException(path + "[" + i + "]: out of the world");
            }
        }
    }

    private static List<TutorialAction> actions(JsonObject json, String key, String path, TutorialSpace space) throws TutorialFormatException {
        if (!json.has(key)) {
            return List.of();
        }
        JsonArray array = array(json.get(key), path + "." + key);
        List<TutorialAction> actions = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            String at = path + "." + key + "[" + i + "]";
            JsonObject action = object(array.get(i), at);
            String type = string(action, "type", at);
            TutorialFormat.Action spec = TutorialFormat.ACTIONS.get(type);
            if (spec == null) {
                throw new TutorialFormatException(at + ".type: unknown action '" + type + "'");
            }
            if (spec.plotOnly() && !space.isInstanced()) {
                throw new TutorialFormatException(at + ": action '" + type + "' only runs inside a tutorial plot");
            }
            JsonObject args = arguments(action, spec.args(), at, "action '" + type + "'");
            for (String textKey : List.of("text", "subtitle")) {
                if (args.has(textKey)) {
                    text(args.get(textKey), at + "." + textKey);
                }
            }
            for (String idKey : List.of("item", "block", "icon", "id", "multiblock")) {
                if (args.has(idKey) && !"scene".equals(type)) {
                    resource(primitiveString(args.get(idKey), at + "." + idKey), at + "." + idKey);
                }
            }
            if (args.has("pos")) {
                position(args.get("pos"), at + ".pos");
            }
            if (args.has("count")) {
                double count = primitiveNumber(args.get("count"), at + ".count");
                if (count < 1 || count > 2304) {
                    throw new TutorialFormatException(at + ".count: between 1 and 2304");
                }
            }
            if ("camera_tour".equals(type)) {
                cameraTour(args.get("shots"), at + ".shots");
            }
            if ("highlight".equals(type) && !args.get("target").isJsonObject()) {
                throw new TutorialFormatException(at + ".target: an object such as {\"viewer_card\": \"tutorial/first_power\"}");
            }
            if ("highlight".equals(type) && args.getAsJsonObject("target").has("trail")
                    && !(args.getAsJsonObject("target").get("trail") instanceof JsonPrimitive trail && trail.isBoolean())) {
                throw new TutorialFormatException(at + ".target.trail: expected true or false");
            }
            if ("highlight".equals(type) && args.getAsJsonObject("target").has("stand")) {
                if (!args.getAsJsonObject("target").has("block") && !args.getAsJsonObject("target").has("area")) {
                    throw new TutorialFormatException(at + ".target.stand: only with a highlighted block or area");
                }
                position(args.getAsJsonObject("target").get("stand"), at + ".target.stand");
            }
            if ("highlight".equals(type) && (args.has("when") || args.has("text"))
                    && !args.getAsJsonObject("target").has("block") && !args.getAsJsonObject("target").has("area")
                    && !args.getAsJsonObject("target").has(TutorialRoute.TEAM_BLOCK)) {
                throw new TutorialFormatException(at + ": 'when' and 'text' are for a highlighted block or area");
            }
            if ("highlight".equals(type) && args.getAsJsonObject("target").has(TutorialRoute.TEAM_BLOCK)
                    && !(args.getAsJsonObject("target").get(TutorialRoute.TEAM_BLOCK) instanceof JsonPrimitive block && Tutorials.SPACE_ELEVATOR.equals(block.getAsString()))) {
                throw new TutorialFormatException(at + ".target.team_block: only " + Tutorials.SPACE_ELEVATOR + " is known per team");
            }
            if (args.has("when")) {
                conditions(args.get("when"), at + ".when");
            }
            actions.add(new TutorialAction(type, args));
        }
        return List.copyOf(actions);
    }

    /** A preview: 1 to 8 shots of 1 to 12 s, 40 s at most in all, each a glide through 2 or more points with a caption and the one thing it names. */
    private static void cameraTour(JsonElement element, String path) throws TutorialFormatException {
        JsonArray shots = array(element, path);
        if (shots.isEmpty() || shots.size() > MAX_TOUR_SHOTS) {
            throw new TutorialFormatException(path + ": between 1 and " + MAX_TOUR_SHOTS + " shots");
        }
        double total = 0;
        for (int i = 0; i < shots.size(); i++) {
            String at = path + "[" + i + "]";
            JsonObject shot = object(shots.get(i), at);
            for (String key : shot.keySet()) {
                if (!Set.of("points", "look_at", "seconds", "caption", "target").contains(key)) {
                    throw new TutorialFormatException(at + "." + key + ": a shot has no argument '" + key + "'");
                }
            }
            JsonArray points = array(required(shot, "points", at), at + ".points");
            if (points.size() < 2) {
                throw new TutorialFormatException(at + ".points: at least two points");
            }
            for (int p = 0; p < points.size(); p++) {
                position(points.get(p), at + ".points[" + p + "]");
            }
            if (shot.has("look_at")) {
                position(shot.get("look_at"), at + ".look_at");
            }
            double seconds = primitiveNumber(required(shot, "seconds", at), at + ".seconds");
            if (seconds < 1 || seconds > 12) {
                throw new TutorialFormatException(at + ".seconds: between 1 and 12");
            }
            total += seconds;
            if (shot.has("caption")) {
                text(shot.get("caption"), at + ".caption");
            }
            if (shot.has("target")) {
                JsonObject target = object(shot.get("target"), at + ".target");
                if (!shot.has("caption") || !target.keySet().equals(Set.of("from", "to"))) {
                    throw new TutorialFormatException(at + ".target: 'from' and 'to', two corners of the thing the shot's caption names");
                }
                position(target.get("from"), at + ".target.from");
                position(target.get("to"), at + ".target.to");
            }
        }
        if (total > MAX_TOUR_SECONDS) {
            throw new TutorialFormatException(path + ": the shots last " + String.format(java.util.Locale.ROOT, "%.1f", total) + " s, more than " + (int) MAX_TOUR_SECONDS + " s");
        }
    }

    private static List<TutorialAction> solution(JsonArray array, String path) throws TutorialFormatException {
        if (array.isEmpty()) {
            throw new TutorialFormatException(path + ": every step needs at least one solution action for the test bot");
        }
        List<TutorialAction> actions = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            String at = path + "[" + i + "]";
            JsonObject action = object(array.get(i), at);
            String type = string(action, "type", at);
            TutorialFormat.Args spec = TutorialFormat.SOLUTIONS.get(type);
            if (spec == null) {
                throw new TutorialFormatException(at + ".type: unknown solution action '" + type + "'");
            }
            JsonObject args = arguments(action, spec, at, "solution '" + type + "'");
            if (args.has("pos")) {
                position(args.get("pos"), at + ".pos");
            }
            if ("client_report".equals(type)) {
                String trigger = primitiveString(args.get("trigger"), at + ".trigger");
                TutorialFormat.Trigger reported = TutorialFormat.TRIGGERS.get(trigger);
                if (reported == null || reported.source() != TutorialFormat.Source.CLIENT) {
                    throw new TutorialFormatException(at + ".trigger: '" + trigger + "' is not reported by the client");
                }
            }
            actions.add(new TutorialAction(type, args));
        }
        return List.copyOf(actions);
    }

    private static JsonObject arguments(JsonObject action, TutorialFormat.Args spec, String path, String what) throws TutorialFormatException {
        JsonObject args = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : action.entrySet()) {
            if (entry.getKey().equals("type")) {
                continue;
            }
            if (!spec.allows(entry.getKey())) {
                throw new TutorialFormatException(path + "." + entry.getKey() + ": " + what + " has no argument '" + entry.getKey() + "'");
            }
            args.add(entry.getKey(), entry.getValue());
        }
        for (String key : spec.required()) {
            if (!args.has(key)) {
                throw new TutorialFormatException(path + "." + key + ": required by " + what);
            }
        }
        return args;
    }

    private static JsonArray conditions(JsonElement element, String path) throws TutorialFormatException {
        JsonArray array = array(element, path);
        for (int i = 0; i < array.size(); i++) {
            Optional<String> error = Conditions.validate(array.get(i));
            if (error.isPresent()) {
                throw new TutorialFormatException(path + "[" + i + "]: " + error.get());
            }
        }
        return array;
    }

    public static TutorialText text(JsonElement element, String path) throws TutorialFormatException {
        if (element instanceof JsonPrimitive primitive && primitive.isString() && !primitive.getAsString().isBlank()) {
            return TutorialText.key(primitive.getAsString());
        }
        if (element != null && element.isJsonObject()) {
            Map<String, String> literal = new HashMap<>();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                if (!Set.of("en", "fr").contains(entry.getKey())) {
                    throw new TutorialFormatException(path + "." + entry.getKey() + ": a free text has only 'en' and 'fr'");
                }
                literal.put(entry.getKey(), primitiveString(entry.getValue(), path + "." + entry.getKey()));
            }
            if (!literal.containsKey("en")) {
                throw new TutorialFormatException(path + ".en: a free text needs English, the fallback");
            }
            return new TutorialText(null, Map.copyOf(literal));
        }
        throw new TutorialFormatException(path + ": a lang key or {\"en\": ..., \"fr\": ...}");
    }

    private static ResourceLocation resource(String value, String path) throws TutorialFormatException {
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            throw new TutorialFormatException(path + ": '" + value + "' is not a resource id");
        }
        return id;
    }

    private static void onlyKeys(JsonObject json, Set<String> allowed, String path) throws TutorialFormatException {
        for (String key : json.keySet()) {
            if (!allowed.contains(key)) {
                throw new TutorialFormatException(join(path, key) + ": unknown field");
            }
        }
    }

    private static JsonElement required(JsonObject json, String key, String path) throws TutorialFormatException {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            throw new TutorialFormatException(join(path, key) + ": required");
        }
        return element;
    }

    private static JsonObject object(@Nullable JsonElement element, String path) throws TutorialFormatException {
        if (element == null || !element.isJsonObject()) {
            throw new TutorialFormatException((path.isEmpty() ? "file" : path) + ": expected an object");
        }
        return element.getAsJsonObject();
    }

    private static JsonArray array(JsonElement element, String path) throws TutorialFormatException {
        if (!element.isJsonArray()) {
            throw new TutorialFormatException(path + ": expected an array");
        }
        return element.getAsJsonArray();
    }

    private static String string(JsonObject json, String key, String path) throws TutorialFormatException {
        return primitiveString(required(json, key, path), join(path, key));
    }

    private static String primitiveString(JsonElement element, String path) throws TutorialFormatException {
        if (element instanceof JsonPrimitive primitive && primitive.isString()) {
            return primitive.getAsString();
        }
        throw new TutorialFormatException(path + ": expected a string");
    }

    private static double primitiveNumber(JsonElement element, String path) throws TutorialFormatException {
        if (element instanceof JsonPrimitive primitive && primitive.isNumber()) {
            return primitive.getAsDouble();
        }
        throw new TutorialFormatException(path + ": expected a number");
    }

    private static double number(JsonObject json, String key, String path) throws TutorialFormatException {
        return primitiveNumber(required(json, key, path), join(path, key));
    }

    private static int integer(JsonObject json, String key, String path, int min, int max) throws TutorialFormatException {
        double value = number(json, key, path);
        if (value != Math.rint(value) || value < min || value > max) {
            throw new TutorialFormatException(join(path, key) + ": an integer between " + min + " and " + max);
        }
        return (int) value;
    }

    private static boolean bool(JsonObject json, String key, String path) throws TutorialFormatException {
        JsonElement element = required(json, key, path);
        if (element instanceof JsonPrimitive primitive && primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        throw new TutorialFormatException(join(path, key) + ": expected true or false");
    }

    private static String join(String path, String key) {
        return path.isEmpty() ? key : path + "." + key;
    }
}
