package fr.thegostsniperfr.arffornia.client.launch;

/** A cable let down from orbit: it goes taut, lifts a train of containers, then is wound up again. No light of its own. */
final class CableLook {
    private static final int GRAPHITE = 0x4A4452;
    private static final int STEEL = 0x8B8594;
    static final int[] CONTAINERS = {0xEFEAE2, 0xD9622B, 0x2F8F86, 0xEFEAE2, 0xC9A23A, 0x2F8F86, 0xD9622B};
    private static final double LINK = 34;
    private static final double HALF_WIDTH = 0.85;

    private CableLook() {
    }

    static void draw(SkyBrush brush, SkyLight light, double t, boolean reduced) {
        double foot = LaunchMotion.cableFoot(t);
        double fade = 1 - LaunchMotion.smooth(LaunchMotion.CABLE_SECONDS - 0.6, LaunchMotion.CABLE_SECONDS, t);
        // The links are fixed to the cable, not to the sky, so its movement can be seen.
        double from = foot;
        for (int link = 0; from < LaunchMotion.TOP; link++) {
            double to = Math.min(LaunchMotion.TOP, from + LINK);
            int colour = (link & 1) == 0 ? GRAPHITE : STEEL;
            float r = (colour >> 16 & 255) / 255F * light.r;
            float g = (colour >> 8 & 255) / 255F * light.g;
            float b = (colour & 255) / 255F * light.b;
            float a0 = (float) (fade * topFade(from));
            float a1 = (float) (fade * topFade(to));
            brush.strip(0, from, 0, HALF_WIDTH, a0, 0, to, 0, HALF_WIDTH, a1, r, g, b, r, g, b);
            from = to;
        }
        SkyShapes.box(brush, light, 0, foot - 5, 2.2, 5, 2.2, 0.5, GRAPHITE, (float) fade);
        int containers = reduced ? 3 : CONTAINERS.length;
        for (int i = containers - 1; i >= 0; i--) {
            double h = LaunchMotion.cabinHeight(t, i);
            if (h < 0 || h >= LaunchMotion.TOP) {
                continue;
            }
            float alpha = (float) (fade * topFade(h) * LaunchMotion.smooth(0, 4, h));
            double turn = 0.5;
            SkyShapes.box(brush, light, 0, h, 4.2, 1.2, 4.2, turn, GRAPHITE, alpha);
            SkyShapes.box(brush, light, 0, h + 1.2, 3.8, 9, 3.8, turn, CONTAINERS[i], alpha);
            SkyShapes.box(brush, light, 0, h + 10.2, 4.2, 1.2, 4.2, turn, GRAPHITE, alpha);
        }
    }

    private static double topFade(double height) {
        return 1 - LaunchMotion.smooth(LaunchMotion.TOP * 0.55, LaunchMotion.TOP, height);
    }
}
