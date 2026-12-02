package fr.thegostsniperfr.arffornia.achievement;

import fr.thegostsniperfr.arffornia.trigger.TriggerArgs;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;

import java.util.Set;

/**
 * Whether an event matches an achievement's trigger arguments (spec 024, the format of 023's {@code complete_when}),
 * through {@link TriggerArgs}. Conditions are checked separately by
 * {@link fr.thegostsniperfr.arffornia.trigger.Conditions}.
 */
public final class Criteria {
    private static final Set<String> RESERVED = Set.of("trigger", "count", "distinct_positions", "conditions");

    private Criteria() {
    }

    public static boolean matches(AchievementDef def, TriggerEvent event) {
        return def.trigger().equals(event.trigger()) && TriggerArgs.matches(def.criteria(), RESERVED, event.args());
    }

    /** What a counter adds for this event: the named field, or the event's amount. */
    public static long increment(AchievementDef def, TriggerEvent event) {
        return def.countField().map(field -> event.args().get(field) instanceof Number n ? n.longValue() : 0L).orElse(event.amount());
    }
}
