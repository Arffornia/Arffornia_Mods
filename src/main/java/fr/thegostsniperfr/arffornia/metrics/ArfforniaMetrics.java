package fr.thegostsniperfr.arffornia.metrics;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * Counters and gauges of the Arffornia mod in the Prometheus text format. TPS, heap and chunks come from the
 * Minecraft Prometheus Exporter in the pack; this only holds what the exporter cannot know. No Minecraft dependency.
 */
public final class ArfforniaMetrics {
    public static final String REWARDS_DELIVERED = "arffornia_rewards_delivered_total";
    public static final String REWARD_CLAIMS = "arffornia_reward_claims_total";
    public static final String MILESTONES_COMPLETED = "arffornia_milestone_deliveries_total";
    public static final String API_ERRORS = "arffornia_api_errors_total";
    public static final String OUTBOX_PENDING = "arffornia_progression_outbox_pending";
    public static final String TUTORIAL_STARTED = "arffornia_tutorial_started_total";
    public static final String TUTORIAL_STEPS = "arffornia_tutorial_steps_total";
    public static final String TUTORIAL_LEFT = "arffornia_tutorial_left_total";
    public static final String TUTORIAL_COMPLETED = "arffornia_tutorial_completed_total";
    public static final String TUTORIAL_TIPS = "arffornia_tutorial_tips_total";
    public static final String TUTORIAL_STEP_SECONDS = "arffornia_tutorial_step_seconds";
    public static final String TUTORIAL_OUTBOX_PENDING = "arffornia_tutorial_outbox_pending";

    private static final double[] SECONDS_BUCKETS = {5, 15, 30, 60, 120, 300, 600, 1800};

    private static final Map<String, String> HELP = Map.ofEntries(
            Map.entry(REWARDS_DELIVERED, "Rewards given to a player after a successful claim, by source."),
            Map.entry(REWARD_CLAIMS, "Reward claim attempts by result: delivered, away, no_room, undeliverable, delivery_failed, rejected, failed."),
            Map.entry(MILESTONES_COMPLETED, "Milestones completed in game (Space Elevator deliveries and admin adds)."),
            Map.entry(API_ERRORS, "Failed calls to the website API by kind: network, 4xx, 5xx."),
            Map.entry(OUTBOX_PENDING, "Milestone events waiting for the website to acknowledge them."),
            Map.entry(TUTORIAL_STARTED, "Tutorials started or resumed, by tutorial and entry point."),
            Map.entry(TUTORIAL_STEPS, "Tutorial steps finished, by tutorial, step and outcome (done or skipped)."),
            Map.entry(TUTORIAL_LEFT, "Tutorials left before the end, by tutorial, step and reason."),
            Map.entry(TUTORIAL_COMPLETED, "Tutorials finished, by tutorial."),
            Map.entry(TUTORIAL_TIPS, "Field guide tips shown, by tip."),
            Map.entry(TUTORIAL_STEP_SECONDS, "Time spent on a tutorial step, by tutorial, step and outcome."),
            Map.entry(TUTORIAL_OUTBOX_PENDING, "Tutorial events waiting for the website to acknowledge them."));

    private static final Map<String, LongAdder> COUNTERS = new ConcurrentHashMap<>();
    private static final Map<String, Supplier<Number>> GAUGES = new ConcurrentHashMap<>();
    private static final Map<String, Histogram> HISTOGRAMS = new ConcurrentHashMap<>();

    private record Histogram(String family, String labels, LongAdder[] buckets, LongAdder count, DoubleAdder sum) {
    }

    private ArfforniaMetrics() {
    }

    /** @param labels alternating label names and values, e.g. {@code "source", "vote"} */
    public static void increment(String name, String... labels) {
        COUNTERS.computeIfAbsent(sample(name, labels), key -> new LongAdder()).increment();
    }

    /** Records a duration in seconds in a histogram with fixed buckets from 5 s to 30 min. */
    public static void observe(String name, double seconds, String... labels) {
        String pairs = pairs(labels);
        Histogram histogram = HISTOGRAMS.computeIfAbsent(name + "|" + pairs, key -> {
            LongAdder[] buckets = new LongAdder[SECONDS_BUCKETS.length];
            for (int i = 0; i < buckets.length; i++) {
                buckets[i] = new LongAdder();
            }
            return new Histogram(name, pairs, buckets, new LongAdder(), new DoubleAdder());
        });
        for (int i = 0; i < SECONDS_BUCKETS.length; i++) {
            if (seconds <= SECONDS_BUCKETS[i]) {
                histogram.buckets[i].increment();
            }
        }
        histogram.count.increment();
        histogram.sum.add(seconds);
    }

    public static void gauge(String name, Supplier<Number> value) {
        GAUGES.put(name, value);
    }

    public static void removeGauge(String name) {
        GAUGES.remove(name);
    }

    public static void reset() {
        COUNTERS.clear();
        GAUGES.clear();
        HISTOGRAMS.clear();
    }

    public static String render() {
        Map<String, Map<String, Number>> byFamily = new TreeMap<>();
        COUNTERS.forEach((sample, adder) -> byFamily.computeIfAbsent(family(sample), f -> new TreeMap<>()).put(sample, adder.sum()));
        GAUGES.forEach((name, supplier) -> byFamily.computeIfAbsent(name, f -> new TreeMap<>()).put(name, supplier.get()));
        StringBuilder out = new StringBuilder();
        renderHistograms(out);
        byFamily.forEach((family, samples) -> {
            out.append("# HELP ").append(family).append(' ').append(HELP.getOrDefault(family, family)).append('\n');
            out.append("# TYPE ").append(family).append(GAUGES.containsKey(family) ? " gauge" : " counter").append('\n');
            samples.forEach((sample, value) -> out.append(sample).append(' ').append(value).append('\n'));
        });
        return out.toString();
    }

    private static void renderHistograms(StringBuilder out) {
        Map<String, Map<String, Histogram>> byFamily = new TreeMap<>();
        HISTOGRAMS.values().forEach(h -> byFamily.computeIfAbsent(h.family, f -> new TreeMap<>()).put(h.labels, h));
        byFamily.forEach((family, series) -> {
            out.append("# HELP ").append(family).append(' ').append(HELP.getOrDefault(family, family)).append('\n');
            out.append("# TYPE ").append(family).append(" histogram\n");
            series.forEach((labels, h) -> {
                String prefix = labels.isEmpty() ? "" : labels + ",";
                for (int i = 0; i < SECONDS_BUCKETS.length; i++) {
                    out.append(family).append("_bucket{").append(prefix).append("le=\"").append((long) SECONDS_BUCKETS[i]).append("\"} ").append(h.buckets[i].sum()).append('\n');
                }
                out.append(family).append("_bucket{").append(prefix).append("le=\"+Inf\"} ").append(h.count.sum()).append('\n');
                String braces = labels.isEmpty() ? "" : "{" + labels + "}";
                out.append(family).append("_sum").append(braces).append(' ').append(h.sum.sum()).append('\n');
                out.append(family).append("_count").append(braces).append(' ').append(h.count.sum()).append('\n');
            });
        });
    }

    private static String family(String sample) {
        int brace = sample.indexOf('{');
        return brace < 0 ? sample : sample.substring(0, brace);
    }

    private static String sample(String name, String[] labels) {
        if (labels.length == 0) {
            return name;
        }
        return name + "{" + pairs(labels) + "}";
    }

    private static String pairs(String[] labels) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i + 1 < labels.length; i += 2) {
            if (i > 0) {
                out.append(',');
            }
            out.append(labels[i]).append("=\"").append(escape(labels[i + 1])).append('"');
        }
        return out.toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
