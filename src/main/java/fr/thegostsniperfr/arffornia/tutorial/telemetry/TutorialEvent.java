package fr.thegostsniperfr.arffornia.tutorial.telemetry;

import java.util.Map;
import java.util.UUID;

/**
 * One funnel event of spec 023 (Telemetry). {@code fields} hold only what the spec lists: tutorial, version, step,
 * step_index, seconds, outcome, entry, party_size, reason and detail. Never chat, positions or free text.
 */
public record TutorialEvent(UUID id, UUID player, String type, long occurredAt, Map<String, String> fields) {
    public static final String WELCOME_CHOICE = "welcome_choice";
    public static final String STARTED = "tutorial_started";
    public static final String STEP_DONE = "tutorial_step_done";
    public static final String LEFT = "tutorial_left";
    public static final String COMPLETED = "tutorial_completed";
    public static final String TIP_SHOWN = "tip_shown";
    public static final String TIP_CATEGORY_CHANGED = "tip_category_changed";
}
