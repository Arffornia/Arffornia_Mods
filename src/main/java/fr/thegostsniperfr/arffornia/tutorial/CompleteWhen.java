package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerArgs;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A step's {@code complete_when}: one trigger, its arguments and optional conditions. Arguments match the event's
 * fields (see {@link TriggerArgs}); {@code block}, {@code item}, {@code machine} and {@code multiblock} may name a
 * {@code #tag}, and {@code count} and {@code seconds} are lower bounds.
 */
public record CompleteWhen(String trigger, JsonObject args, JsonArray conditions) {
    private static final Set<String> RESERVED = Set.of("trigger", "conditions", "count", "seconds", "area", "pos");
    static final Set<String> TAGGABLE = Set.of("block", "item", "machine", "multiblock");

    /** Answers whether a registry id is in a tag; {@code kind} is {@code block} or {@code item}. */
    public interface Tags {
        boolean contains(String kind, String id, String tag);

        Tags NONE = (kind, id, tag) -> false;
    }

    public boolean matches(TriggerEvent event, Tags tags) {
        if (!trigger.equals(event.trigger())) {
            return false;
        }
        JsonObject plain = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : args.entrySet()) {
            String key = entry.getKey();
            if (TAGGABLE.contains(key) && entry.getValue().isJsonPrimitive() && entry.getValue().getAsString().startsWith("#")) {
                Object actual = event.args().get(key);
                String kind = "item".equals(key) ? "item" : "block";
                if (actual == null || !tags.contains(kind, actual.toString(), entry.getValue().getAsString().substring(1))) {
                    return false;
                }
            } else {
                plain.add(key, entry.getValue());
            }
        }
        if (args.has("count") && event.amount() < args.get("count").getAsLong()) {
            return false;
        }
        if (args.has("seconds") && !"wait".equals(trigger)
                && !(event.args().get("seconds") instanceof Number n && n.doubleValue() >= args.get("seconds").getAsDouble())) {
            return false;
        }
        return TriggerArgs.matches(plain, RESERVED, event.args());
    }

    /** Whether the event happened where {@code pos} asks, relative to the plot; true for a trigger that names no place. */
    public boolean isAt(TriggerEvent event, @Nullable BlockPos origin) {
        return requiredPos(origin).map(pos -> event.equals(event.at(pos))).orElse(true);
    }

    public Optional<BlockPos> requiredPos(@Nullable BlockPos origin) {
        return origin == null || !args.has("pos") ? Optional.empty() : Optional.of(TutorialActions.at(origin, args.getAsJsonArray("pos")));
    }

    public boolean isWait() {
        return "wait".equals(trigger);
    }

    public int waitTicks() {
        return (int) Math.ceil(args.get("seconds").getAsDouble() * 20);
    }

    /** Whether the step waits for an item in the inventory, however it got there: no event says a stack left a container. */
    public boolean isHeld() {
        return "item_held".equals(trigger);
    }

    public boolean isHeldBy(Conditions.Context player) {
        return player.itemCount(args.get("item").getAsString()) >= (args.has("count") ? args.get("count").getAsInt() : 1);
    }

    public boolean isArea() {
        return "enter_area".equals(trigger);
    }

    /** Whether a position is in the step's area; a relative area is offset by {@code origin}. */
    public boolean inArea(double x, double y, double z, @Nullable BlockPos origin) {
        JsonObject area = args.getAsJsonObject("area");
        JsonArray from = area.getAsJsonArray("from");
        JsonArray to = area.getAsJsonArray("to");
        boolean relative = !area.has("relative") || area.get("relative").getAsBoolean();
        BlockPos offset = relative && origin != null ? origin : BlockPos.ZERO;
        double[] p = {x - offset.getX(), y - offset.getY(), z - offset.getZ()};
        for (int axis = 0; axis < 3; axis++) {
            double a = from.get(axis).getAsDouble();
            double b = to.get(axis).getAsDouble();
            if (p[axis] < Math.min(a, b) || p[axis] >= Math.max(a, b) + 1) {
                return false;
            }
        }
        return true;
    }
}
