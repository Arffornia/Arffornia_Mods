package fr.thegostsniperfr.arffornia.rocket;

import java.util.ArrayList;
import java.util.List;

/** The steps of one flight as a player reads them, from the lever until the rocket can leave again. */
public record RocketTimeline(List<Step> steps) {
    private static final double CLIMB = 17, HOLD_BOOSTERS = 4;

    /** @param until seconds after the lever at which the next step starts */
    public record Step(String name, double from, double until) {
    }

    public static RocketTimeline of(RocketMotion.Timing timing) {
        List<Step> steps = new ArrayList<>();
        add(steps, "countdown", timing.liftoff);
        add(steps, "ascent", timing.liftoff + CLIMB);
        if (timing.boosters) {
            add(steps, "boosters", timing.boostersCaught + HOLD_BOOSTERS);
        }
        add(steps, "ship", timing.shipCaught);
        add(steps, "lowering", timing.seated());
        add(steps, "refuel", timing.end);
        return new RocketTimeline(List.copyOf(steps));
    }

    private static void add(List<Step> steps, String name, double until) {
        steps.add(new Step(name, steps.isEmpty() ? 0 : steps.getLast().until(), until));
    }

    /** The step under way; before the lever's moment it is the first one. */
    public int index(double seconds) {
        for (int i = 0; i < steps.size(); i++) {
            if (seconds < steps.get(i).until()) {
                return i;
            }
        }
        return steps.size() - 1;
    }

    /** The rocket itself is on its way back or home already; its boosters come down before it. */
    public boolean isReturning(double seconds) {
        return seconds >= steps.stream().filter(step -> step.name().equals("ship")).findFirst().orElseThrow().from();
    }

    /** How much of step {@code index} is over, from 0 to 1. */
    public float progress(int index, double seconds) {
        Step step = steps.get(index);
        return (float) Math.clamp((seconds - step.from()) / (step.until() - step.from()), 0, 1);
    }
}
