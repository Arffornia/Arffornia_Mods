package fr.thegostsniperfr.arffornia.achievement;

import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** What an event changes in a player's goals: the one evaluation behind achievements and path quests. */
public final class GoalEvaluator {
    public record Reached<G extends Goal>(G goal, AchievementDef.Level level) {
    }

    public record Counted<G extends Goal>(G goal, long before, long after) {
    }

    /** {@code state} is the given instance when nothing changed. */
    public record Outcome<G extends Goal>(AchievementState state, List<Reached<G>> reached, List<Counted<G>> counted) {
    }

    private GoalEvaluator() {
    }

    /** {@code holds} is asked last, only for a goal the event matches: conditions may read the world. */
    public static <G extends Goal> Outcome<G> evaluate(AchievementState original, Collection<G> goals, TriggerEvent event, long now, Predicate<G> holds) {
        AchievementState state = original;
        List<Reached<G>> reached = new ArrayList<>();
        List<Counted<G>> counted = new ArrayList<>();
        for (G goal : goals) {
            Set<Integer> held = state.levelsOf(goal.id());
            if (held.size() >= goal.levels().size() || !Criteria.matches(goal, event) || !holds.test(goal)) {
                continue;
            }
            long value;
            if (goal.isCounter()) {
                if (goal.distinctPositions()) {
                    String position = event.position().orElse(null);
                    if (position == null || state.hasPosition(goal.id(), position)) {
                        continue;
                    }
                    state = state.withPosition(goal.id(), position);
                }
                long before = state.progressOf(goal.id());
                value = before + Math.max(0, Criteria.increment(goal, event));
                state = state.withProgress(goal.id(), value);
                counted.add(new Counted<>(goal, before, value));
            } else {
                value = event.args().get("value") instanceof Number n ? n.longValue() : 1L;
            }
            for (AchievementDef.Level level : Ladder.reached(goal.levels(), value, held)) {
                state = state.withUnlock(goal.id(), level.level(), now);
                reached.add(new Reached<>(goal, level));
            }
        }
        return new Outcome<>(state, reached, counted);
    }
}
