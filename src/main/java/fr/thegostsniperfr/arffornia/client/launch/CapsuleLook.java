package fr.thegostsniperfr.arffornia.client.launch;

import fr.thegostsniperfr.arffornia.client.launch.SkyShapes.Band;

/** A solid capsule on a tall column of vapour that the wind slowly bends and thins. No light of its own. */
final class CapsuleLook {
    static final int SPRITES = 4;
    private static final int PUFFS = 300;
    private static final int PUFFS_REDUCED = 90;
    private static final double LIFE = LaunchMotion.lifeSeconds(fr.thegostsniperfr.arffornia.launch.LaunchLook.CAPSULE);
    private static final Band[] HULL = {
            new Band(0, 1.1, 1.2, 1.9, 0x3A3440),
            new Band(1.2, 1.9, 2.4, 2.0, 0xD9622B),
            new Band(2.4, 2.0, 7.6, 2.0, 0xEFEAE2),
            new Band(7.6, 2.0, 8.6, 1.95, 0x3A3440),
            new Band(8.6, 1.95, 11.4, 1.15, 0xEFEAE2),
            new Band(11.4, 1.15, 13, 0.15, 0x3A3440)};

    private CapsuleLook() {
    }

    static void vapour(SkyBrush brush, SkyLight light, double t, double seed, boolean reduced) {
        int puffs = reduced ? PUFFS_REDUCED : PUFFS;
        double growth = reduced ? 1.8 : 1;
        double thinning = 1 - LaunchMotion.smooth(LaunchMotion.RISE_SECONDS + 2, LIFE, t);
        for (int i = 0; i < puffs; i++) {
            double born = LaunchMotion.RISE_SECONDS * Math.pow((i + 0.5) / puffs, 0.62);
            double age = t - born;
            if (age <= 0) {
                break;
            }
            double h = LaunchMotion.height(born);
            double jitter = noise(i, seed);
            double spread = Math.sqrt(age);
            double u = LaunchMotion.lean(born) + LaunchMotion.wind(h, seed) * age + (jitter - 0.5) * 2.2 * spread;
            double half = (2.4 + 1.7 * spread) * (1 + h / 900) * (0.8 + 0.5 * noise(i * 7 + 3, seed)) * growth;
            double fresh = LaunchMotion.smooth(0, 0.25, age);
            // Old puffs go one by one rather than all together, so the column breaks up instead of fading like a picture.
            double last = LaunchMotion.smooth(0, 0.35, thinning * 1.35 - noise(i * 13 + 5, seed) * 0.95 + 0.0);
            float alpha = (float) (0.8 * fresh * last / (1 + age * 0.045));
            if (alpha < 0.01F) {
                continue;
            }
            float shade = (float) (0.9 + 0.1 * jitter);
            brush.puff(u, h - 1.5, (noise(i * 3 + 1, seed) - 0.5) * 2 * spread, half, i & (SPRITES - 1), SPRITES, (i & 4) != 0,
                    light.r * shade, light.g * shade, light.b * shade, alpha);
        }
    }

    static void hull(SkyBrush brush, SkyLight light, double t) {
        if (t >= LaunchMotion.RISE_SECONDS) {
            return;
        }
        double h = LaunchMotion.height(t);
        double dt = 0.05;
        double rise = Math.max(0.5, LaunchMotion.height(t + dt) - h);
        double tilt = (LaunchMotion.lean(t + dt) - LaunchMotion.lean(t)) / rise;
        float alpha = (float) (1 - LaunchMotion.smooth(LaunchMotion.RISE_SECONDS - 0.7, LaunchMotion.RISE_SECONDS, t));
        SkyShapes.hull(brush, light, HULL, LaunchMotion.lean(t), h, tilt, 1.25, alpha);
    }

    private static double noise(int i, double seed) {
        double v = Math.sin(i * 12.9898 + seed * 78.233) * 43758.5453;
        return v - Math.floor(v);
    }
}
