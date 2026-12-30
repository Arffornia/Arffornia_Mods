package fr.thegostsniperfr.arffornia.trigger;

import java.util.Map;

import static fr.thegostsniperfr.arffornia.trigger.TriggerFields.Kind.FLAG;
import static fr.thegostsniperfr.arffornia.trigger.TriggerFields.Kind.NUMBER;
import static fr.thegostsniperfr.arffornia.trigger.TriggerFields.Kind.TEXT;

/**
 * The triggers this mod publishes on the {@link TriggerBus} and the fields each event carries: a document that asks for
 * anything else would wait for an event that never comes. {@code TriggerFieldsTest} compares it with the publishers.
 */
public final class TriggerFields {
    public enum Kind { TEXT, NUMBER, FLAG }

    /** {@code positioned}: the event says where, so {@code distinct_positions} means something. */
    public record Trigger(boolean positioned, Map<String, Kind> fields) {
    }

    public static final Map<String, Trigger> PUBLISHED = Map.ofEntries(
            Map.entry("place_block", new Trigger(true, Map.of("block", TEXT))),
            Map.entry("break_block", new Trigger(true, Map.of("block", TEXT))),
            Map.entry("interact_block", new Trigger(true, Map.of("block", TEXT))),
            Map.entry("item_crafted", new Trigger(false, Map.of("item", TEXT))),
            Map.entry("item_obtained", new Trigger(false, Map.of("item", TEXT))),
            Map.entry("machine_output", new Trigger(false, Map.of("machine", TEXT))),
            Map.entry("machine_unpowered", new Trigger(true, Map.of("machine", TEXT, "seconds", NUMBER))),
            Map.entry("recipe_locked", new Trigger(false, Map.of("machine", TEXT))),
            Map.entry("multiblock_formed", new Trigger(true, Map.of("multiblock", TEXT))),
            Map.entry("port_opened", new Trigger(true, Map.of("block", TEXT))),
            Map.entry("milestone_targeted", new Trigger(false, Map.of("milestone", TEXT))),
            Map.entry("milestone_delivered", new Trigger(false, Map.of("milestone", TEXT, "all", FLAG))),
            Map.entry("stage_opened", new Trigger(false, Map.of("stage", NUMBER, "last", FLAG))),
            Map.entry("elevator_built", new Trigger(true, Map.of("phase", NUMBER))),
            Map.entry("team_joined", new Trigger(false, Map.of())),
            Map.entry("claim_entered", new Trigger(false, Map.of("foreign", FLAG, "own", FLAG))),
            Map.entry("crate_opened", new Trigger(false, Map.of("crate", TEXT, "rarity", TEXT))),
            Map.entry("tutorial_completed", new Trigger(false, Map.of("tutorial", TEXT, "party", NUMBER))),
            Map.entry("night", new Trigger(false, Map.of())),
            Map.entry("reward_waiting", new Trigger(false, Map.of())),
            Map.entry("station_left", new Trigger(false, Map.of())),
            Map.entry("player_died", new Trigger(true, Map.of("damage_type", TEXT))),
            Map.entry("entity_killed", new Trigger(false, Map.of("entity", TEXT))),
            Map.entry("advancement_earned", new Trigger(false, Map.of("advancement", TEXT))),
            Map.entry("biomes_explored", new Trigger(false, Map.of("value", NUMBER))),
            Map.entry("stat_reached", new Trigger(false, Map.of("stat", TEXT, "value", NUMBER))));

    private TriggerFields() {
    }
}
