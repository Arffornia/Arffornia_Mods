package fr.thegostsniperfr.arffornia.client.gui;

/**
 * How much of a moving, glowing or burning thing shows, from 0 (off) to 1 (on), given only the on/off its machine syncs: it comes up
 * quickly, rides over the empty tick between two pieces of coal, and dies down softly. The first look takes the state as
 * it is, so what already burns when the player arrives does not light up again. Time comes from the caller: the clock in
 * a screen, the world's ticks in the world, where a pause must hold it.
 */
public final class LiveLevel {
    static final long RISE_MS = 300;
    static final long HOLD_MS = 250;
    static final long FADE_MS = 900;

    private float share = -1;
    private long lastMs;
    private long lastOnMs;

    public float update(boolean isOn, long nowMs) {
        if (share < 0) {
            share = isOn ? 1 : 0;
            lastOnMs = isOn ? nowMs : nowMs - HOLD_MS;
        } else if (isOn) {
            share = Math.min(1, share + Math.max(0, nowMs - lastMs) / (float) RISE_MS);
            lastOnMs = nowMs;
        } else {
            long fading = nowMs - Math.max(lastMs, lastOnMs + HOLD_MS);
            share = Math.max(0, share - Math.max(0, fading) / (float) FADE_MS);
        }
        lastMs = nowMs;
        return level();
    }

    /** The level of the last {@link #update}, 0 before any. */
    public float level() {
        float k = Math.max(0, share);
        return k * k * (3 - 2 * k);
    }

    /** The unrest of a fire at {@code seconds}, in [0, 1]: slow enough to breathe, never the same beat twice in a row. */
    public static float flicker(float seconds) {
        return 0.5F + 0.25F * (float) Math.sin(seconds * 7.1F) + 0.15F * (float) Math.sin(seconds * 12.7F + 1) + 0.1F * (float) Math.sin(seconds * 21.3F + 2);
    }

    /** A packed light moved towards full light; the light map is filtered, so a fraction of a level shows. */
    public static int towardsFullLight(int packed, float k) {
        int block = packed & 0xFFFF;
        int sky = packed >>> 16 & 0xFFFF;
        block = Math.round(block + (240 - block) * k);
        sky = Math.round(sky + (240 - sky) * k);
        return block | sky << 16;
    }
}
