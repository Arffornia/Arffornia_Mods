package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TriggerMatchingTest {
    private static CompleteWhen when(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        String trigger = object.remove("trigger").getAsString();
        return new CompleteWhen(trigger, object, new JsonArray());
    }

    private static final CompleteWhen.Tags PLANKS = (kind, id, tag) -> "item".equals(kind) && "minecraft:planks".equals(tag) && id.endsWith("_planks");

    @Test
    void aMilestoneTriggerMatchesItsMilestoneOnly() {
        CompleteWhen when = when("{\"trigger\": \"milestone_targeted\", \"milestone\": \"first_power\"}");

        assertTrue(when.matches(TriggerEvent.of("milestone_targeted", Map.of("milestone", "first_power")), CompleteWhen.Tags.NONE));
        assertFalse(when.matches(TriggerEvent.of("milestone_targeted", Map.of("milestone", "other")), CompleteWhen.Tags.NONE));
        assertFalse(when.matches(TriggerEvent.of("milestone_delivered", Map.of("milestone", "first_power")), CompleteWhen.Tags.NONE));
    }

    @Test
    void anItemTagAndACountAreChecked() {
        CompleteWhen when = when("{\"trigger\": \"item_crafted\", \"item\": \"#minecraft:planks\", \"count\": 4}");

        assertTrue(when.matches(TriggerEvent.of("item_crafted", Map.of("item", "minecraft:oak_planks")).withAmount(4), PLANKS));
        assertFalse(when.matches(TriggerEvent.of("item_crafted", Map.of("item", "minecraft:oak_planks")).withAmount(3), PLANKS));
        assertFalse(when.matches(TriggerEvent.of("item_crafted", Map.of("item", "minecraft:stick")).withAmount(4), PLANKS));
    }

    @Test
    void aTriggerWithoutArgumentsMatchesAnyEventOfItsName() {
        assertTrue(when("{\"trigger\": \"place_block\"}").matches(TriggerEvent.of("place_block", Map.of("block", "minecraft:stone")), CompleteWhen.Tags.NONE));
    }

    @Test
    void secondsAreALowerBound() {
        CompleteWhen when = when("{\"trigger\": \"machine_unpowered\", \"seconds\": 20}");

        assertTrue(when.matches(TriggerEvent.of("machine_unpowered", Map.of("seconds", 25)), CompleteWhen.Tags.NONE));
        assertFalse(when.matches(TriggerEvent.of("machine_unpowered", Map.of("seconds", 5)), CompleteWhen.Tags.NONE));
    }

    @Test
    void aRelativeAreaIsOffsetByThePlotOrigin() {
        CompleteWhen when = when("{\"trigger\": \"enter_area\", \"area\": {\"from\": [0, 0, 0], \"to\": [2, 2, 2]}}");
        BlockPos origin = new BlockPos(1024, 64, 0);

        assertTrue(when.inArea(1025.5, 65, 1.5, origin));
        assertFalse(when.inArea(1027.5, 65, 1.5, origin));
        assertFalse(when.inArea(1.5, 1, 1.5, origin));
    }

    @Test
    void tutorialConditionsAreValidatedAndEvaluated() {
        Conditions.Context context = new Conditions.Context() {
            @Override
            public long dayTime() {
                return 0;
            }

            @Override
            public String dimension() {
                return "minecraft:overworld";
            }

            @Override
            public boolean blockNearby(String block, int radius, boolean below) {
                return false;
            }

            @Override
            public boolean inTeam() {
                return true;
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

            @Override
            public int itemCount(String item) {
                return "minecraft:diamond".equals(item) ? 2 : 0;
            }

            @Override
            public String tutorialStatus(String tutorialId) {
                return "arffornia:new_player".equals(tutorialId) ? "completed" : "not_started";
            }
        };
        JsonArray conditions = JsonParser.parseString("""
                [{"type": "has_item", "item": "minecraft:diamond", "count": 2},
                 {"type": "tutorial_status", "id": "arffornia:new_player", "status": "completed"},
                 {"type": "not", "conditions": [{"type": "stage_at_least", "n": 2}]},
                 {"type": "in_team"}]
                """).getAsJsonArray();

        conditions.forEach(c -> assertTrue(Conditions.validate(c).isEmpty(), c.toString()));
        assertTrue(Conditions.all(conditions, "arffornia:first_steps", context));
        assertEquals("condition 'team_has' needs exactly one of 'milestone' or 'block'",
                Conditions.validate(JsonParser.parseString("{\"type\": \"team_has\"}")).orElseThrow());
    }
}
