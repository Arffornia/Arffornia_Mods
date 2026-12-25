package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AchievementLogicTest {
    private static AchievementDef def(String json) {
        return AchievementDef.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    private static final AchievementDef GOAL_GETTER = def("""
            {"id":"arffornia:goal_getter","category":"progression","source":"game","name":{"en":"Goal Getter","fr":"Chasseur d'objectifs"},
             "description":{"en":"Deliver %target% milestones","fr":"Livre %target% jalons"},"icon":{"item":"minecraft:target"},
             "visibility":"visible","announce":"team","criteria":{"trigger":"milestone_delivered","count":true},
             "levels":[{"level":1,"tier":"bronze","target":10},{"level":2,"tier":"silver","target":50},{"level":3,"tier":"gold","target":150,"announce":"server"}]}
            """);

    private static final Conditions.Context NIGHT_NEAR_ELEVATOR = new Conditions.Context() {
        public long dayTime() { return 20000; }
        public String dimension() { return "minecraft:overworld"; }
        public boolean blockNearby(String block, int radius, boolean below) { return block.equals("arffornia:space_elevator") && below; }
        public boolean inTeam() { return true; }
        public int stage() { return 3; }
        public boolean hasPermission(String node) { return false; }
        public boolean firstOnServer(String achievementId) { return true; }
    };

    @Test
    void an_entry_without_levels_is_skipped_not_fatal() {
        String json = "{\"version\":3,\"achievements\":[{\"id\":\"a:bad\",\"levels\":[]},"
                + "{\"id\":\"a:ok\",\"name\":{\"en\":\"x\"},\"description\":{\"en\":\"x\"},\"criteria\":{\"trigger\":\"team_joined\"},\"tier\":\"bronze\"}]}";

        assertEquals(List.of("a:ok"), AchievementCatalogue.parse(json).achievements().stream().map(AchievementDef::id).toList());
    }

    @Test
    void the_bundled_catalogue_parses_all_46_entries() throws Exception {
        String json = Files.readString(Path.of("src/main/resources/assets/arffornia/achievements/catalogue.json"), StandardCharsets.UTF_8);
        JsonObject file = JsonParser.parseString(json).getAsJsonObject();

        AchievementCatalogue catalogue = AchievementCatalogue.parse(file.toString());

        assertEquals(46, catalogue.achievements().size());
    }

    @Test
    void the_tour_badge_carries_no_reward_since_the_tour_itself_gives_the_key() throws Exception {
        String json = Files.readString(Path.of("src/main/resources/assets/arffornia/achievements/catalogue.json"), StandardCharsets.UTF_8);
        JsonObject liftoff = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("achievements").asList().stream()
                .map(e -> e.getAsJsonObject()).filter(o -> o.get("id").getAsString().equals("arffornia:liftoff")).findFirst().orElseThrow();

        assertFalse(liftoff.has("rewards"));
    }

    @Test
    void a_series_names_its_level_and_renders_the_target() {
        assertEquals("Chasseur d'objectifs II", GOAL_GETTER.nameIn("fr_fr", 2));
        assertEquals("Deliver 150 milestones", GOAL_GETTER.descriptionIn("en_us", 3));
        assertEquals("server", GOAL_GETTER.level(3).orElseThrow().announce());
        assertEquals("team", GOAL_GETTER.level(1).orElseThrow().announce());
    }

    @Test
    void a_counter_reaches_every_level_under_its_value_once() {
        List<AchievementDef.Level> reached = Ladder.reached(GOAL_GETTER.levels(), 60, Set.of(1));

        assertEquals(List.of(2), reached.stream().map(AchievementDef.Level::level).toList());
    }

    @Test
    void the_half_way_toast_shows_once_when_the_mark_is_crossed() {
        assertTrue(Ladder.halfWayCrossed(GOAL_GETTER.levels(), 4, 5, Set.of()).isPresent());
        assertFalse(Ladder.halfWayCrossed(GOAL_GETTER.levels(), 5, 6, Set.of()).isPresent());
        assertEquals(2, Ladder.halfWayCrossed(GOAL_GETTER.levels(), 24, 26, Set.of(1)).orElseThrow().level());
    }

    @Test
    void criteria_compare_arguments_bounds_and_true_flags() {
        AchievementDef lastStage = def("""
                {"id":"a:b","name":{"en":"x"},"description":{"en":"x"},"criteria":{"trigger":"stage_opened","last":true},"tier":"diamond"}""");
        AchievementDef party = def("""
                {"id":"a:c","name":{"en":"x"},"description":{"en":"x"},"criteria":{"trigger":"tutorial_completed","tutorial":"arffornia:new_player","min_party":2},"tier":"bronze"}""");

        assertTrue(Criteria.matches(lastStage, TriggerEvent.of("stage_opened", Map.of("stage", 11, "last", true))));
        assertFalse(Criteria.matches(lastStage, TriggerEvent.of("stage_opened", Map.of("stage", 4, "last", false))));
        assertTrue(Criteria.matches(party, TriggerEvent.of("tutorial_completed", Map.of("tutorial", "arffornia:new_player", "party", 3))));
        assertFalse(Criteria.matches(party, TriggerEvent.of("tutorial_completed", Map.of("tutorial", "arffornia:new_player", "party", 1))));
        assertFalse(Criteria.matches(party, TriggerEvent.of("item_crafted")));
    }

    @Test
    void conditions_check_the_night_and_the_elevator_below() {
        AchievementDef cake = def("""
                {"id":"a:cake","name":{"en":"x"},"description":{"en":"x"},"tier":"bronze","visibility":"secret",
                 "criteria":{"trigger":"place_block","block":"minecraft:cake","conditions":[
                   {"type":"time_of_day","from":18000,"to":23000},{"type":"block_nearby","block":"arffornia:space_elevator","radius":1,"below":true}]}}""");

        assertTrue(Conditions.all(cake.conditions(), cake.id(), NIGHT_NEAR_ELEVATOR));
        assertFalse(Conditions.holds(JsonParser.parseString("{\"type\":\"moon_phase\"}").getAsJsonObject(), cake.id(), NIGHT_NEAR_ELEVATOR));
        assertTrue(Conditions.inRange(500, 22000, 2000));
    }

    @Test
    void a_seasonal_window_bounds_the_trigger() {
        AchievementDef pumpkin = def("""
                {"id":"a:p","name":{"en":"x"},"description":{"en":"x"},"tier":"bronze","criteria":{"trigger":"item_obtained"},
                 "available":{"from":"2026-10-31T00:00:00+01:00","until":"2026-11-02T23:59:59+01:00"}}""");

        assertTrue(pumpkin.inWindow(Instant.parse("2026-11-01T12:00:00Z")));
        assertFalse(pumpkin.inWindow(Instant.parse("2026-11-03T12:00:00Z")));
    }

    @Test
    void the_record_replaces_unlocks_but_keeps_the_ones_still_in_the_outbox() {
        AchievementState local = AchievementState.EMPTY.withProgress("a:x", 12).withUnlock("a:revoked", 1, 5).withUnlock("a:pending", 1, 6);

        AchievementState merged = local.mergedWithRecord(Map.of("a:z#2", 9L), Map.of("a:x", 7L), Set.of("a:pending#1"));

        assertEquals(Set.of(), merged.levelsOf("a:revoked"));
        assertEquals(Set.of(1), merged.levelsOf("a:pending"));
        assertEquals(Set.of(2), merged.levelsOf("a:z"));
        assertEquals(12, merged.progressOf("a:x"));
    }

    @Test
    void paused_and_out_of_order_refusals_stay_in_the_outbox_and_a_wrong_source_leaves_it() {
        var paused = new AchievementsClient.UnlockResult(java.util.UUID.randomUUID(), "a:x", 1, "refused", "paused");
        var order = new AchievementsClient.UnlockResult(java.util.UUID.randomUUID(), "a:x", 2, "refused", "level_order");
        var wrong = new AchievementsClient.UnlockResult(java.util.UUID.randomUUID(), "a:x", 1, "refused", "wrong_source");

        assertFalse(paused.settled());
        assertFalse(order.settled());
        assertTrue(wrong.settled());
    }

    @Test
    void a_tier_worth_one_point_reads_point_without_an_s() {
        assertEquals("toast.arffornia.achievement.tier.one", ((TranslatableContents) Tier.BRONZE.scoreLine(1).getContents()).getKey());
        assertEquals("toast.arffornia.achievement.tier", ((TranslatableContents) Tier.SILVER.scoreLine(3).getContents()).getKey());
    }
}
