package fr.thegostsniperfr.arffornia.achievement;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Which levels a value reaches, and when a counter deserves its single half-way toast (Steam's advice). */
public final class Ladder {
    private Ladder() {
    }

    /** Levels at or under {@code value} not unlocked yet, lowest first. */
    public static List<AchievementDef.Level> reached(List<AchievementDef.Level> levels, long value, Set<Integer> unlocked) {
        List<AchievementDef.Level> reached = new ArrayList<>();
        for (AchievementDef.Level level : levels) {
            if (level.target() <= value && !unlocked.contains(level.level())) {
                reached.add(level);
            }
        }
        return reached;
    }

    /**
     * The level whose half-way mark the counter just crossed from {@code before} to {@code after}, if any. Only
     * targets of 4 or more get one, so a "2 of 3" never shows.
     */
    public static Optional<AchievementDef.Level> halfWayCrossed(List<AchievementDef.Level> levels, long before, long after, Set<Integer> unlocked) {
        for (AchievementDef.Level level : levels) {
            if (unlocked.contains(level.level())) {
                continue;
            }
            long half = level.target() / 2;
            return level.target() >= 4 && before < half && after >= half && after < level.target() ? Optional.of(level) : Optional.empty();
        }
        return Optional.empty();
    }
}
