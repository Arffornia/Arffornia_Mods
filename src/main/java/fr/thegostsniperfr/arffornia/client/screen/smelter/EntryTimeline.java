package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.config.ClientConfig.MachineEntry;

/**
 * The arrivals of an open-machine screen, as pure functions of the fraction {@code t} of the arrival played: where the
 * model is, how lit it is, and how far each part of the panel has come in. Every arrival ends on {@link #SETTLED}, the
 * screen as it stays, so skipping one never leaves a half-drawn screen.
 * <ul>
 *     <li>{@link MachineEntry#FLY_IN}: the model starts where the block stood in the world, at its size and angle, and
 *     the view dives onto it while the world dims and the panel fades in around it.</li>
 *     <li>{@link MachineEntry#IGNITION}: the panel is there from the first frame around a cold, dark kiln; the firebox catches with a
 *     burst of sparks, the light and a heat glow surge, then the bath fills to its level.</li>
 *     <li>{@link MachineEntry#ASSEMBLY}: the panel unfolds from its middle, the model turns into place, the charge and fuel
 *     column slides in from the left, the output from the right and the inventory rises row by row.</li>
 * </ul>
 */
public final class EntryTimeline {
    /** Fraction of the ignition arrival at which the firebox catches. */
    static final float IGNITE_AT = 0.08F;
    static final int SPARKS = 28;
    private static final float SPARK_LIFE = 0.55F;

    /**
     * Where the fly-in starts, relative to the settled view: the model's offset in GUI px, its scale as a share of the
     * settled scale, and the yaw and pitch to add, in degrees.
     */
    public record Start(float dx, float dy, float scale, float yaw, float pitch) {
        public static final Start SETTLED = new Start(0, 0, 1, 0, 0);
    }

    /**
     * One frame of an arrival. Model: offset in GUI px, scale share, yaw and pitch added in degrees. {@code dim} is the
     * world's darkening, {@code chrome} the panel's opacity, {@code reveal} the share of the panel's height unfolded,
     * {@code labels} and {@code leaders} the opacity of the text and of the part lines. The slides are how far a group
     * still is from its place (1 out, 0 in). {@code light} scales the model's brightness, {@code warmth} turns it to
     * fire colour, {@code glow} is the heat bloom, {@code flame} the fire's height, {@code bath} the share of the bath
     * level shown, and {@code sparkAge} the seconds since the sparks flew (negative: none).
     */
    public record Frame(float modelDx, float modelDy, float modelScale, float yaw, float pitch,
                        float dim, float chrome, float reveal, float labels, float leaders,
                        float leftSlide, float rightSlide,
                        float light, float warmth, float glow, float flame, float bath, float sparkAge) {
        public boolean settled() {
            return this == SETTLED;
        }
    }

    public static final Frame SETTLED = new Frame(0, 0, 1, 0, 0, 1, 1, 1, 1, 1, 0, 0, 1, 0, 0, 1, 1, -1);

    private EntryTimeline() {
    }

    /** Each arrival stays under 0.8 s: long enough to read as one gesture, short enough never to be waited for. */
    public static float seconds(MachineEntry entry) {
        return switch (entry) {
            case FLY_IN -> 0.7F;
            case IGNITION -> 0.8F;
            case ASSEMBLY -> 0.75F;
        };
    }

    public static Frame at(MachineEntry entry, float t, Start start) {
        if (t >= 1) {
            return SETTLED;
        }
        float k = Math.max(0, t);
        return switch (entry) {
            case FLY_IN -> flyIn(k, start);
            case IGNITION -> ignition(k);
            case ASSEMBLY -> assembly(k);
        };
    }

    private static Frame flyIn(float t, Start start) {
        // fast off the block, slow onto the panel: the dive starts at once, so the first frames already read as motion
        float travel = outCubic(seg(t, 0, 0.85F));
        float rest = 1 - travel;
        // scale in log space: a dive from far reads as constant speed, a linear scale would crawl at the start
        float scale = (float) Math.exp(Math.log(Math.max(0.05F, start.scale())) * rest);
        float dim = outCubic(seg(t, 0.05F, 0.5F));
        // a short cross-fade: the world's kiln and the panel's never show together for more than a frame or two
        float chrome = outCubic(seg(t, 0.42F, 0.62F));
        return new Frame(start.dx() * rest, start.dy() * rest, scale, start.yaw() * rest, start.pitch() * rest,
                dim, chrome, 1, seg(t, 0.55F, 0.85F), seg(t, 0.6F, 0.95F), 0, 0, 1, 0, 0, 1, 1, -1);
    }

    private static Frame ignition(float t) {
        float dim = outCubic(seg(t, 0, 0.3F));
        float lit = outCubic(seg(t, IGNITE_AT, 0.7F));
        float light = 0.22F + 0.78F * lit;
        float warmth = seg(t, IGNITE_AT, 0.35F) * (1 - seg(t, 0.35F, 1));
        float glow = outCubic(seg(t, IGNITE_AT, 0.28F)) * (1 - inOutCubic(seg(t, 0.28F, 1)));
        float flame = Math.max(0, outBack(seg(t, IGNITE_AT, 0.5F)));
        float bath = inOutCubic(seg(t, 0.3F, 0.85F));
        float sparkAge = t >= IGNITE_AT ? (t - IGNITE_AT) * seconds(MachineEntry.IGNITION) : -1;
        float scale = 0.96F + 0.04F * outBack(seg(t, IGNITE_AT, 0.6F));
        return new Frame(0, 0, scale, 0, 0, dim, 1, 1, seg(t, 0.5F, 0.85F), seg(t, 0.6F, 0.95F), 0, 0,
                light, warmth, glow, flame, bath, sparkAge);
    }

    private static Frame assembly(float t) {
        float reveal = 0.3F + 0.7F * outCubic(seg(t, 0, 0.3F));
        float turn = outCubic(seg(t, 0.05F, 0.8F));
        float scale = 0.55F + 0.45F * outBack(seg(t, 0.08F, 0.65F));
        float left = 1 - outCubic(seg(t, 0.18F, 0.52F));
        float right = 1 - outCubic(seg(t, 0.28F, 0.62F));
        return new Frame(0, 10 * (1 - turn), scale, -100 * (1 - turn), -14 * (1 - turn), outCubic(seg(t, 0, 0.3F)), 1, reveal, seg(t, 0.55F, 0.9F),
                seg(t, 0.7F, 1), left, right, 1, 0, 0, 1, 1, -1);
    }

    /** How far inventory row {@code row} (0 top .. 3 hotbar) still is below its place during an assembly, 1 out .. 0 in. */
    public static float inventoryRowOut(MachineEntry entry, float t, int row) {
        if (entry != MachineEntry.ASSEMBLY || t >= 1) {
            return 0;
        }
        return 1 - outCubic(seg(t, 0.35F + 0.04F * row, 0.62F + 0.04F * row));
    }

    /**
     * Spark {@code index} at {@code age} seconds after the ignition, from the firebox: x, y in model px (y up) and its
     * opacity into {@code out}; opacity 0 when it is spent. Fixed per index, so a recorded arrival is the same each time.
     */
    static void spark(int index, float age, float[] out) {
        float life = SPARK_LIFE * (0.55F + 0.45F * hash(index, 3));
        if (age < 0 || age > life) {
            out[2] = 0;
            return;
        }
        float angle = (float) Math.toRadians(-70 + 140 * hash(index, 1));
        float speed = 26 + 30 * hash(index, 2);
        float vx = (float) Math.sin(angle) * speed;
        float vy = (float) Math.cos(angle) * speed;
        out[0] = vx * age;
        out[1] = vy * age - 0.5F * 70 * age * age;
        out[2] = 1 - age / life;
    }

    /** A stable pseudo-random number in [0, 1) for a spark and a channel. */
    static float hash(int index, int channel) {
        int h = index * 0x9E3779B1 + channel * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h >>> 8) / (float) (1 << 24);
    }

    static float seg(float t, float from, float to) {
        return Math.max(0, Math.min(1, (t - from) / (to - from)));
    }

    static float outCubic(float k) {
        float rest = 1 - k;
        return 1 - rest * rest * rest;
    }

    static float inOutCubic(float k) {
        return k < 0.5F ? 4 * k * k * k : 1 - (float) Math.pow(-2 * k + 2, 3) / 2;
    }

    /** Ease out with a small overshoot past 1 before it settles. */
    static float outBack(float k) {
        float c1 = 1.70158F;
        float c3 = c1 + 1;
        float m = k - 1;
        return 1 + c3 * m * m * m + c1 * m * m;
    }
}
