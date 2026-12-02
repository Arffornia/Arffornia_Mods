package fr.thegostsniperfr.arffornia.achievement;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoticePlanTest {
    private static AchievementsClient.Notice notice(long id, String achievement, String source) {
        return new AchievementsClient.Notice(id, achievement, 1, source, 1_000L, Map.of("en", achievement), "bronze", "team");
    }

    @Test
    void backfilled_unlocks_add_up_to_one_summary_and_are_not_celebrated_one_by_one() {
        List<AchievementsClient.Notice> notices = List.of(notice(1, "a:one", "backfill"), notice(2, "a:two", "backfill"), notice(3, "a:three", "backfill"));

        NoticePlan plan = NoticePlan.of(AchievementState.EMPTY, notices);

        assertEquals(3, plan.backfilled());
        assertEquals(List.of(), plan.celebrate());
    }

    @Test
    void a_web_unlock_is_celebrated_beside_the_backfill_summary() {
        NoticePlan plan = NoticePlan.of(AchievementState.EMPTY, List.of(notice(1, "a:vote", "web"), notice(2, "a:old", "backfill")));

        assertEquals(List.of("a:vote"), plan.celebrate().stream().map(AchievementsClient.Notice::achievementId).toList());
    }

    @Test
    void a_notice_already_seen_is_acknowledged_but_not_toasted_again() {
        AchievementState seen = AchievementState.EMPTY.withUnlock("a:vote", 1, 500L);

        NoticePlan plan = NoticePlan.of(seen, List.of(notice(7, "a:vote", "web")));

        assertEquals(List.of(), plan.celebrate());
        assertEquals(List.of(7L), plan.acknowledge());
    }

    @Test
    void the_same_notice_sent_twice_is_toasted_once() {
        NoticePlan first = NoticePlan.of(AchievementState.EMPTY, List.of(notice(1, "a:vote", "web")));

        NoticePlan second = NoticePlan.of(first.state(), List.of(notice(1, "a:vote", "web")));

        assertEquals(List.of(1, 0), List.of(first.celebrate().size(), second.celebrate().size()));
    }

    @Test
    void every_notice_lands_in_the_attachment() {
        NoticePlan plan = NoticePlan.of(AchievementState.EMPTY, List.of(notice(1, "a:vote", "web"), notice(2, "a:old", "backfill")));

        assertTrue(plan.state().has("a:vote", 1) && plan.state().has("a:old", 1));
    }
}
