package fr.thegostsniperfr.arffornia.achievement;

import java.util.ArrayList;
import java.util.List;

/**
 * What a batch of website notices does in game (spec 024): web and admin unlocks are each celebrated once, backfilled
 * ones only add to a single summary toast, and every notice is acknowledged, seen or not.
 */
public record NoticePlan(AchievementState state, List<AchievementsClient.Notice> celebrate, int backfilled, List<Long> acknowledge) {

    public static NoticePlan of(AchievementState state, List<AchievementsClient.Notice> notices) {
        List<AchievementsClient.Notice> celebrate = new ArrayList<>();
        List<Long> acknowledge = new ArrayList<>();
        int backfilled = 0;
        for (AchievementsClient.Notice notice : notices) {
            acknowledge.add(notice.id());
            boolean seen = state.seen().contains(AchievementState.key(notice.achievementId(), notice.level()));
            state = state.withUnlock(notice.achievementId(), notice.level(), notice.unlockedAt());
            if (seen) {
                continue;
            }
            if ("backfill".equals(notice.source())) {
                backfilled++;
            } else {
                celebrate.add(notice);
            }
        }
        return new NoticePlan(state, List.copyOf(celebrate), backfilled, List.copyOf(acknowledge));
    }
}
