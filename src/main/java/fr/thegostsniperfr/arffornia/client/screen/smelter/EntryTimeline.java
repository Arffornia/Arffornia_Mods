package fr.thegostsniperfr.arffornia.client.screen.smelter;

/**
 * The arrival of an open-machine screen, as pure functions of the fraction {@code t} of it played. It starts on the
 * player's own view of the block (see {@link ArrivalCamera}); the camera turns and backs away to the screen's framing
 * while the kiln's front wall melts away and the kiln flares up: the light climbs from the world's to full, the fire
 * surges with sparks and a heat glow, and the bath fills to its level. The panel fades in around the model before it lands.
 * The arrival flies a copy of the model: the machine stays drawn in the world behind it.
 * It ends on {@link #SETTLED}, the screen as it stays, so skipping it never leaves a half-drawn screen.
 */
public final class EntryTimeline {
    /** The whole arrival; every step below is a share of it. */
    public static final float SECONDS = 0.6F;
    /** Fraction of the arrival at which the fire surges, as the front wall has half melted. */
    static final float IGNITE_AT = 0.32F;
    static final int SPARKS = 28;
    private static final float SPARK_LIFE = 0.4F;
    static final float TRAVEL_END = 0.8F;

    /**
     * One frame of the arrival. {@code travel} is the share of the camera's way (eased), {@code shell} the opacity of
     * the kiln's front wall, {@code worldLight} how much of the world's light is left (1 the block's own light, 0 full
     * light), {@code dim} the world's darkening, {@code chrome} the panel's opacity, {@code labels} and {@code leaders}
     * the opacity of the text and of the part lines. {@code warmth} turns the model to fire colour, {@code glow} is the
     * heat bloom, {@code flame} the fire's height (1 its normal height), {@code bath} the share of the bath level shown,
     * and {@code sparkAge} the seconds since the sparks flew (negative: none).
     */
    public record Frame(float travel, float shell, float worldLight, float dim, float chrome, float labels, float leaders,
                        float warmth, float glow, float flame, float bath, float sparkAge) {
        public boolean settled() {
            return this == SETTLED;
        }
    }

    public static final Frame SETTLED = new Frame(1, 0, 0, 1, 1, 1, 1, 0, 0, 1, 1, -1);

    private EntryTimeline() {
    }

    public static Frame at(float t) {
        if (t >= 1) {
            return SETTLED;
        }
        float k = Math.max(0, t);
        // slow off the world view, so the first frames still read as the block the player clicked, slow onto the panel
        // half ease-out: the model leaves its place as soon as the player clicks, and still lands softly
        float way = seg(k, 0, TRAVEL_END);
        float travel = (outCubic(way) + inOutCubic(way)) / 2;
        float shell = 1 - inOutCubic(seg(k, 0.16F, 0.48F));
        float worldLight = 1 - outCubic(seg(k, 0.1F, 0.55F));
        float dim = outCubic(seg(k, 0.08F, 0.6F));
        // the frame draws in over the second half, gently on both ends so it never pops, and is whole before the camera lands
        float chrome = inOutCubic(seg(k, 0.5F, 0.75F));
        float warmth = seg(k, IGNITE_AT, 0.5F) * (1 - seg(k, 0.5F, 1));
        float glow = outCubic(seg(k, IGNITE_AT, 0.45F)) * (1 - inOutCubic(seg(k, 0.45F, 1)));
        // the fire surges past its height and settles back
        float flame = 1 + 0.7F * (float) Math.sin(Math.PI * seg(k, IGNITE_AT, 0.75F));
        float bath = inOutCubic(seg(k, 0.4F, 0.9F));
        float sparkAge = k >= IGNITE_AT ? (k - IGNITE_AT) * SECONDS : -1;
        return new Frame(travel, shell, worldLight, dim, chrome, seg(k, 0.68F, 0.92F), seg(k, 0.75F, 0.98F), warmth, glow, flame,
                bath, sparkAge);
    }

    /**
     * Spark {@code index} at {@code age} seconds after the surge, from the firebox: x, y in model px (y up) and its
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
}
