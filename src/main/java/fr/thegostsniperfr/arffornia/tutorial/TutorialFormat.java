package fr.thegostsniperfr.arffornia.tutorial;

import java.util.Map;
import java.util.Set;

/**
 * The typed triggers, actions and solution steps a tutorial file may use (spec 023 Triggers, conditions, actions).
 * An unknown type or argument fails the load; a new type is a code change with a test.
 */
public final class TutorialFormat {
    /** Arguments of a type: those it must have and those it may have. */
    public record Args(Set<String> required, Set<String> optional) {
        boolean allows(String key) {
            return required.contains(key) || optional.contains(key);
        }

        static Args of(Set<String> required, Set<String> optional) {
            return new Args(required, optional);
        }
    }

    /**
     * How a trigger is fired. {@code CLIENT} triggers are reported by the client and only pace a tutorial (spec 023
     * Architecture): they never complete a step that grants anything.
     */
    public enum Source {
        EVENT,
        TICK,
        CLIENT
    }

    public record Trigger(Args args, Source source) {
    }

    private static final Set<String> NONE = Set.of();

    public static final Map<String, Trigger> TRIGGERS = Map.ofEntries(
            Map.entry("enter_area", new Trigger(Args.of(Set.of("area"), NONE), Source.TICK)),
            Map.entry("interact_block", new Trigger(Args.of(NONE, Set.of("block")), Source.EVENT)),
            Map.entry("place_block", new Trigger(Args.of(NONE, Set.of("block", "pos", "facing")), Source.EVENT)),
            Map.entry("break_block", new Trigger(Args.of(NONE, Set.of("block")), Source.EVENT)),
            Map.entry("item_obtained", new Trigger(Args.of(NONE, Set.of("item", "count")), Source.EVENT)),
            Map.entry("item_held", new Trigger(Args.of(Set.of("item"), Set.of("count")), Source.TICK)),
            Map.entry("item_crafted", new Trigger(Args.of(NONE, Set.of("item", "count")), Source.EVENT)),
            Map.entry("machine_output", new Trigger(Args.of(NONE, Set.of("machine", "count")), Source.EVENT)),
            Map.entry("multiblock_formed", new Trigger(Args.of(NONE, Set.of("multiblock")), Source.EVENT)),
            Map.entry("port_opened", new Trigger(Args.of(NONE, Set.of("block", "pos")), Source.EVENT)),
            Map.entry("elevator_built", new Trigger(Args.of(NONE, Set.of("phase")), Source.EVENT)),
            Map.entry("milestone_targeted", new Trigger(Args.of(NONE, Set.of("milestone")), Source.EVENT)),
            Map.entry("milestone_delivered", new Trigger(Args.of(NONE, Set.of("milestone")), Source.EVENT)),
            Map.entry("stage_opened", new Trigger(Args.of(NONE, Set.of("stage")), Source.EVENT)),
            Map.entry("recipe_locked", new Trigger(Args.of(NONE, Set.of("machine")), Source.EVENT)),
            Map.entry("machine_unpowered", new Trigger(Args.of(NONE, Set.of("machine", "seconds")), Source.EVENT)),
            Map.entry("team_joined", new Trigger(Args.of(NONE, NONE), Source.EVENT)),
            Map.entry("claim_entered", new Trigger(Args.of(NONE, Set.of("foreign", "own")), Source.EVENT)),
            Map.entry("player_died", new Trigger(Args.of(NONE, Set.of("damage_type")), Source.EVENT)),
            Map.entry("night", new Trigger(Args.of(NONE, NONE), Source.EVENT)),
            Map.entry("biomes_explored", new Trigger(Args.of(NONE, Set.of("min_value")), Source.EVENT)),
            Map.entry("reward_waiting", new Trigger(Args.of(NONE, NONE), Source.EVENT)),
            Map.entry("station_left", new Trigger(Args.of(NONE, NONE), Source.EVENT)),
            Map.entry("screen_opened", new Trigger(Args.of(NONE, Set.of("screen")), Source.CLIENT)),
            Map.entry("pause_menu_closed", new Trigger(Args.of(NONE, NONE), Source.CLIENT)),
            Map.entry("cinematic_done", new Trigger(Args.of(NONE, NONE), Source.CLIENT)),
            Map.entry("confirm", new Trigger(Args.of(NONE, NONE), Source.CLIENT)),
            Map.entry("wait", new Trigger(Args.of(Set.of("seconds"), NONE), Source.TICK)));

    /**
     * Where an action runs. {@code SERVER} actions are done by the engine; {@code CLIENT} ones are drawn by the client
     * through {@link TutorialHooks#clientAction}. {@code plotOnly} actions change the world or the inventory and are
     * refused outside an instanced tutorial.
     */
    public record Action(Args args, boolean client, boolean plotOnly) {
    }

    public static final Map<String, Action> ACTIONS = Map.ofEntries(
            Map.entry("message", new Action(Args.of(Set.of("text"), NONE), false, false)),
            Map.entry("title", new Action(Args.of(Set.of("text"), Set.of("subtitle")), false, false)),
            Map.entry("close_screen", new Action(Args.of(NONE, NONE), false, false)),
            Map.entry("toast", new Action(Args.of(Set.of("text"), Set.of("icon", "known")), true, false)),
            Map.entry("hud", new Action(Args.of(NONE, Set.of("icon", "text", "progress")), true, false)),
            Map.entry("highlight", new Action(Args.of(Set.of("target"), Set.of("when", "text")), true, false)),
            Map.entry("hologram", new Action(Args.of(Set.of("multiblock"), Set.of("pos")), true, false)),
            Map.entry("scene", new Action(Args.of(Set.of("id"), NONE), true, false)),
            Map.entry("camera_path", new Action(Args.of(Set.of("points"), Set.of("seconds", "look_at")), true, true)),
            Map.entry("camera_tour", new Action(Args.of(Set.of("shots"), NONE), true, true)),
            Map.entry("give", new Action(Args.of(Set.of("item"), Set.of("count")), false, true)),
            Map.entry("stock", new Action(Args.of(Set.of("pos", "item"), Set.of("count")), false, true)),
            Map.entry("clear", new Action(Args.of(NONE, Set.of("item")), false, true)),
            Map.entry("set_block", new Action(Args.of(Set.of("pos", "block"), NONE), false, true)),
            Map.entry("power_on", new Action(Args.of(Set.of("group"), NONE), true, true)),
            Map.entry("launch_tower", new Action(Args.of(NONE, NONE), false, true)),
            Map.entry("sound", new Action(Args.of(Set.of("id"), Set.of("volume", "pitch")), false, false)),
            Map.entry("particles", new Action(Args.of(Set.of("id"), Set.of("pos", "count", "item")), false, false)),
            Map.entry("teleport", new Action(Args.of(Set.of("pos"), Set.of("yaw", "pitch")), false, true)));

    /**
     * Actions replayed for the steps before the one a resumed tutorial or a rebuilt plot starts at: the factory's state and what the
     * steps handed out, never what only tells the player something (messages, titles, sounds, the camera).
     */
    public static final Set<String> REPLAYED_ON_REBUILD = Set.of("set_block", "power_on", "give", "stock", "clear");

    /** What the test bot can do to pass a step (spec 023 {@code solution}). */
    public static final Map<String, Args> SOLUTIONS = Map.ofEntries(
            Map.entry("target_milestone", Args.of(Set.of("milestone"), NONE)),
            Map.entry("deliver_milestone", Args.of(Set.of("milestone"), NONE)),
            Map.entry("place_block", Args.of(Set.of("pos", "block"), Set.of("facing"))),
            Map.entry("build_elevator", Args.of(NONE, Set.of("phase"))),
            Map.entry("break_block", Args.of(Set.of("pos"), NONE)),
            Map.entry("interact_block", Args.of(Set.of("pos"), Set.of("item"))),
            Map.entry("craft_item", Args.of(Set.of("item"), Set.of("count"))),
            Map.entry("obtain_item", Args.of(Set.of("item"), Set.of("count"))),
            Map.entry("insert_item", Args.of(Set.of("pos", "item"), Set.of("count", "slot"))),
            Map.entry("move_to", Args.of(Set.of("pos"), NONE)),
            Map.entry("wait", Args.of(Set.of("seconds"), NONE)),
            Map.entry("client_report", Args.of(Set.of("trigger"), Set.of("screen"))));

    private TutorialFormat() {
    }
}
