package fr.thegostsniperfr.arffornia.recap;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.network.ClientboundRecapPacket;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * What the website says happened since a player's last visit (Arffornia_Website, docs/api/recap.md), cut down to what is
 * read at a glance: the most useful facts first, then the next step.
 *
 * @param next what to do now, or empty when the website names nothing
 */
public record Recap(List<String> facts, String next) {
    public static final Recap NOTHING = new Recap(List.of(), "");

    private static final int MOST_LINES = 3;
    /** The team's own stage comes last: {@code StageNews} already tells it on the player's return. */
    private static final List<String> MOST_USEFUL_FIRST = List.of("team_milestones", "contract", "other_stages", "team_stage");
    private static final String NEXT_STEP = "next_step";

    /** Anything that is not the documented answer tells nothing. */
    public static Recap parse(@Nullable JsonElement answer) {
        if (!(answer instanceof JsonObject json) || !(json.get("shown") instanceof JsonElement shown) || !shown.isJsonPrimitive() || !shown.getAsBoolean()
                || !(json.get("facts") instanceof JsonElement facts) || !facts.isJsonArray()) {
            return NOTHING;
        }
        List<JsonElement> told = facts.getAsJsonArray().asList();
        String next = textOf(told, NEXT_STEP);
        Stream<String> known = MOST_USEFUL_FIRST.stream().map(type -> textOf(told, type)).filter(text -> !text.isEmpty());
        return new Recap(known.limit(next.isEmpty() ? MOST_LINES : MOST_LINES - 1).toList(), next);
    }

    private static String textOf(List<JsonElement> facts, String type) {
        return facts.stream().filter(JsonElement::isJsonObject).map(JsonElement::getAsJsonObject)
                .filter(fact -> type.equals(string(fact.get("type")))).map(fact -> string(fact.get("text"))).filter(Objects::nonNull)
                .map(String::strip).filter(text -> text.length() <= ClientboundRecapPacket.LONGEST_TEXT).findFirst().orElse("");
    }

    @Nullable
    private static String string(@Nullable JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    public boolean isEmpty() {
        return facts.isEmpty() && next.isEmpty();
    }
}
