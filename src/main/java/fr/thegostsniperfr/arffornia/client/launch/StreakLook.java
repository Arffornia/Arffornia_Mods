package fr.thegostsniperfr.arffornia.client.launch;

/** A thin line of fire with a hard edge and no halo. Its two boosters fall away, then it burns white to the top. */
final class StreakLook {
    private static final int STEPS = 26;
    private static final double TAIL_SECONDS = 2.6;
    private static final double SMOKE_SECONDS = 7;
    private static final float[] CORE = {1, 0.97F, 0.86F};
    private static final float[] HOT = {1, 0.72F, 0.24F};
    private static final float[] EMBER = {0.86F, 0.27F, 0.07F};
    private static final float[] SECOND = {0.86F, 0.93F, 1};

    private StreakLook() {
    }

    static void draw(SkyBrush brush, SkyLight light, double t, boolean reduced) {
        double end = LaunchMotion.lifeSeconds(fr.thegostsniperfr.arffornia.launch.LaunchLook.STREAK);
        double head = Math.min(t, LaunchMotion.RISE_SECONDS);
        smoke(brush, light, t, head);
        if (!reduced && t > LaunchMotion.STAGING_SECONDS && t < LaunchMotion.STAGING_SECONDS + 3.5) {
            booster(brush, t, -1);
            booster(brush, t, 1);
        }
        double burn = 1 - LaunchMotion.smooth(LaunchMotion.RISE_SECONDS, LaunchMotion.RISE_SECONDS + 1.2, t);
        double second = LaunchMotion.smooth(LaunchMotion.STAGING_SECONDS, LaunchMotion.STAGING_SECONDS + 1.2, t);
        float[] hot = {mix(HOT[0], SECOND[0], second), mix(HOT[1], SECOND[1], second), mix(HOT[2], SECOND[2], second)};
        float[] cold = {mix(EMBER[0], HOT[0], second), mix(EMBER[1], HOT[1], second), mix(EMBER[2], HOT[2], second)};
        double tail = Math.min(TAIL_SECONDS, head) * burn;
        double width = 1.5 * (1 + LaunchMotion.height(head) / 1100);
        if (tail > 0.02) {
            ribbon(brush, head, tail, width, hot, cold, 1);
            ribbon(brush, head, tail * 0.35, width * 0.5, CORE, hot, 1);
        }
        // What stays at the top is a new star.
        double star = LaunchMotion.smooth(0, 0.3, t) * (1 - LaunchMotion.smooth(end - 2.5, end, t));
        double h = LaunchMotion.height(head);
        double u = LaunchMotion.lean(head);
        diamond(brush, u, h, width * (0.75 + 0.5 * burn), second > 0.5 ? SECOND : CORE, (float) star);
    }

    private static void ribbon(SkyBrush brush, double head, double tail, double width, float[] hot, float[] cold, float strength) {
        for (int i = 0; i < STEPS; i++) {
            double p0 = i / (double) STEPS;
            double p1 = (i + 1) / (double) STEPS;
            double t0 = head - tail * p0;
            double t1 = head - tail * p1;
            brush.strip(LaunchMotion.lean(t0), LaunchMotion.height(t0), 0, width * (1 - 0.85 * p0), (float) (strength * (1 - p0 * p0)),
                    LaunchMotion.lean(t1), LaunchMotion.height(t1), 0, width * (1 - 0.85 * p1), (float) (strength * (1 - p1 * p1)),
                    mix(hot[0], cold[0], p0), mix(hot[1], cold[1], p0), mix(hot[2], cold[2], p0),
                    mix(hot[0], cold[0], p1), mix(hot[1], cold[1], p1), mix(hot[2], cold[2], p1));
        }
    }

    private static void smoke(SkyBrush brush, SkyLight light, double t, double head) {
        double oldest = Math.max(0, t - SMOKE_SECONDS);
        for (int i = 0; i < STEPS && oldest < head; i++) {
            double t0 = head - (head - oldest) * i / STEPS;
            double t1 = head - (head - oldest) * (i + 1) / STEPS;
            float a0 = (float) (0.4 * (1 - (t - t0) / SMOKE_SECONDS));
            float a1 = (float) (0.4 * (1 - (t - t1) / SMOKE_SECONDS));
            brush.strip(LaunchMotion.lean(t0), LaunchMotion.height(t0), 0, 0.9 + 0.35 * (t - t0), a0,
                    LaunchMotion.lean(t1), LaunchMotion.height(t1), 0, 0.9 + 0.35 * (t - t1), a1,
                    light.r, light.g, light.b, light.r, light.g, light.b);
        }
    }

    private static void booster(SkyBrush brush, double t, int side) {
        double age = t - LaunchMotion.STAGING_SECONDS;
        float alpha = (float) (1 - LaunchMotion.smooth(1.4, 3.5, age));
        double tail = Math.min(0.5, age);
        for (int i = 0; i < 6; i++) {
            double a0 = age - tail * i / 6;
            double a1 = age - tail * (i + 1) / 6;
            brush.strip(boosterU(a0, side), boosterH(a0), 0, 1.3 * (1 - i / 7.0), alpha * (1 - i / 6F),
                    boosterU(a1, side), boosterH(a1), 0, 1.3 * (1 - (i + 1) / 7.0), alpha * (1 - (i + 1) / 6F),
                    HOT[0], HOT[1], HOT[2], EMBER[0], EMBER[1], EMBER[2]);
        }
    }

    private static double boosterU(double age, int side) {
        return LaunchMotion.lean(LaunchMotion.STAGING_SECONDS) + side * 22 * age + 8 * age;
    }

    private static double boosterH(double age) {
        return LaunchMotion.height(LaunchMotion.STAGING_SECONDS) + 75 * age - 32 * age * age;
    }

    private static void diamond(SkyBrush brush, double u, double h, double half, float[] c, float alpha) {
        brush.strip(u, h - half * 1.6, 0, 0, alpha, u, h, 0, half, alpha, c[0], c[1], c[2], c[0], c[1], c[2]);
        brush.strip(u, h, 0, half, alpha, u, h + half * 2.2, 0, 0, alpha, c[0], c[1], c[2], c[0], c[1], c[2]);
    }

    private static float mix(float from, float to, double p) {
        return (float) (from + (to - from) * p);
    }
}
