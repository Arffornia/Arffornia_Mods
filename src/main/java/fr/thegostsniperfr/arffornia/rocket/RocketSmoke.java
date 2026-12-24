package fr.thegostsniperfr.arffornia.rocket;

import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.BOOSTER_RADIUS;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.BX;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.GRIP;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.PAD;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.SHIP_RADIUS;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Timing;

import java.util.Arrays;

/**
 * Every puff of a flight, drawn once from a seed: birth place and second, speed and life, sizes, drag and weight. The
 * graphics card moves each one from its age alone, so the list is uploaded once and never touched again. Ported from
 * {@code c5_fx.mjs}. Blocks and seconds.
 */
public final class RocketSmoke {
    public static final int SMOKE = 0, STEAM = 1, WATER = 2, ICE = 3, FIRE = 4, SPARK = 5, TRAIL = 6, DUST = 7;
    /** Floats of a puff: x y z second, vx vy vz life, size0 size1 drag weight, seed kind floor roll. */
    public static final int STRIDE = 16;
    private static final double TRENCH = 17.7, HOSE_Y = PAD + 96;
    /** Seconds between two entries of {@link #from} and {@link #to}. */
    private static final double SLICE = 0.25;

    public final float[] puffs;
    public final int count;
    public final int peak;
    private final double begins;
    private final int[] from;
    private final int[] to;

    private RocketSmoke(float[] puffs, int count) {
        this.puffs = puffs;
        this.count = count;
        this.peak = peakAlive(puffs, count);
        begins = count == 0 ? 0 : puffs[3];
        double ends = begins;
        for (int i = 0; i < count; i++) {
            ends = Math.max(ends, puffs[i * STRIDE + 3] + puffs[i * STRIDE + 7]);
        }
        int slices = (int) ((ends - begins) / SLICE) + 1;
        from = new int[slices];
        to = new int[slices];
        Arrays.fill(from, count);
        for (int i = 0; i < count; i++) {
            int first = (int) ((puffs[i * STRIDE + 3] - begins) / SLICE);
            int last = Math.min(slices - 1, (int) ((puffs[i * STRIDE + 3] + puffs[i * STRIDE + 7] - begins) / SLICE));
            for (int s = first; s <= last; s++) {
                from[s] = Math.min(from[s], i);
                to[s] = Math.max(to[s], i + 1);
            }
        }
    }

    private int slice(double t) {
        double s = (t - begins) / SLICE;
        return s < 0 || s >= from.length ? -1 : (int) s;
    }

    /** The one range of puffs that holds everything alive at a moment; the list is sorted by birth. */
    public int first(double t) {
        int s = slice(t);
        return s < 0 ? 0 : Math.min(from[s], to[s]);
    }

    public int end(double t) {
        int s = slice(t);
        return s < 0 ? 0 : to[s];
    }

    public int alive(double t) {
        int n = 0;
        for (int i = first(t); i < end(t); i++) {
            double age = t - puffs[i * STRIDE + 3];
            n += age >= 0 && age < puffs[i * STRIDE + 7] ? 1 : 0;
        }
        return n;
    }

    static int peakAlive(float[] puffs, int count) {
        float[] births = new float[count];
        float[] deaths = new float[count];
        for (int i = 0; i < count; i++) {
            births[i] = puffs[i * STRIDE + 3];
            deaths[i] = births[i] + puffs[i * STRIDE + 7];
        }
        Arrays.sort(births);
        Arrays.sort(deaths);
        int most = 0;
        for (int b = 0, d = 0; b < count; b++) {
            while (deaths[d] <= births[b]) {
                d++;
            }
            most = Math.max(most, b + 1 - d);
        }
        return most;
    }

    // ------------------------------------------------------------------ builder

    private static final class Bank {
        private int seed;
        private float[] data = new float[STRIDE * 32768];
        private int count;

        Bank(int seed) {
            this.seed = (int) (seed * 2654435761L);
        }

        double next() {
            seed += 0x6d2b79f5;
            int t = (seed ^ seed >>> 15) * (1 | seed);
            t = t + (t ^ t >>> 7) * (61 | t) ^ t;
            return ((t ^ t >>> 14) & 0xFFFFFFFFL) / 4294967296.0;
        }

        double in(double a, double b) {
            return a + (b - a) * next();
        }

        void add(double x, double y, double z, double t, double vx, double vy, double vz, double life,
                 double s0, double s1, double drag, double weight, int kind, double floor, double roll) {
            if ((count + 1) * STRIDE > data.length) {
                data = Arrays.copyOf(data, data.length * 2);
            }
            double[] v = {x, y, z, t, vx, vy, vz, life, s0, s1, drag, weight, next(), kind, floor, roll};
            for (int i = 0; i < STRIDE; i++) {
                data[count * STRIDE + i] = (float) v[i];
            }
            count++;
        }

        /** Over the cap, an even share of the puffs is dropped and the others are drawn larger. */
        RocketSmoke build(int cap) {
            double keep = Math.min(1, cap * 0.985 / Math.max(1, peakAlive(data, count)));
            float larger = (float) Math.min(1.75, Math.pow(keep, -0.36));
            Integer[] order = new Integer[count];
            int kept = 0;
            double share = 0;
            for (int i = 0; i < count; i++) {
                share += keep;
                if (share >= 1) {
                    share -= 1;
                    order[kept++] = i;
                }
            }
            Arrays.sort(order, 0, kept, (a, b) -> Float.compare(data[a * STRIDE + 3], data[b * STRIDE + 3]));
            float[] out = new float[kept * STRIDE];
            for (int i = 0; i < kept; i++) {
                System.arraycopy(data, order[i] * STRIDE, out, i * STRIDE, STRIDE);
                out[i * STRIDE + 8] *= larger;
                out[i * STRIDE + 9] *= larger;
            }
            return new RocketSmoke(out, kept);
        }
    }

    /** World place, in blocks from the foot of the tower, of a point given at rest on the ship or a booster. */
    public static void place(RocketPose pose, RocketBone bone, double x, double y, double z, double[] out) {
        double ox = bone == RocketBone.SHIP ? 0 : bone == RocketBone.BOOSTER_R ? BX : -BX;
        double rx = Math.toRadians(pose.get(bone, RocketPose.TURN_X)), ry = Math.toRadians(pose.get(bone, RocketPose.TURN_Y)), rz = Math.toRadians(pose.get(bone, RocketPose.TURN_Z));
        double px = x - ox, py = y - PAD, pz = z;
        double y1 = py * Math.cos(rx) - pz * Math.sin(rx), z1 = py * Math.sin(rx) + pz * Math.cos(rx);
        double x2 = px * Math.cos(ry) + z1 * Math.sin(ry), z2 = -px * Math.sin(ry) + z1 * Math.cos(ry);
        out[0] = (x2 * Math.cos(rz) - y1 * Math.sin(rz) + ox + pose.get(bone, RocketPose.X)) / 16;
        out[1] = (x2 * Math.sin(rz) + y1 * Math.cos(rz) + PAD + pose.get(bone, RocketPose.Y)) / 16;
        out[2] = (z2 + pose.get(bone, RocketPose.Z)) / 16;
    }

    public static RocketSmoke flight(Timing g, int cap) {
        Bank b = new Bank(11 + g.grade.ordinal());
        RocketPose pose = new RocketPose();
        double f = g.liftoff, ig = g.ignition, power = new double[] {0.6, 1, 1.3}[g.grade.ordinal()] * g.level.power();
        // fire thrown out of both ends of the trench
        for (int i = 0; i < 520 * power; i++) {
            int s = i % 2 == 0 ? -1 : 1;
            b.add(s * b.in(7.4, 8.4), TRENCH + b.in(-0.7, 0.9), b.in(-3.3, 3.3), b.in(ig, f + 1.3),
                    s * b.in(22, 42) * Math.min(1, 0.55 + 0.45 * power), b.in(-2, 7), b.in(-5, 5), b.in(0.25, 0.7), b.in(1, 1.7), b.in(0.3, 0.9), 2.2, -4, FIRE, 0, 0);
        }
        // two wings of smoke: thrown out, falling off the deck, rolling over the ground
        for (int i = 0; i < 10500 * power; i++) {
            int s = i % 2 == 0 ? -1 : 1;
            double k = b.next(), t = ig + 0.3 + (f + 1.65 - ig) * Math.pow(b.next(), 0.85);
            double wide = b.next() < 0.34 ? 26 : 11;
            b.add(s * b.in(7.6, 9.2), TRENCH + b.in(-1, 1.4), b.in(-3.4, 3.4), t,
                    s * b.in(12, 40) * (0.65 + 0.35 * power), b.in(-3, 5), b.in(-wide, wide) * (0.7 + 0.3 * power),
                    b.in(3.6, 7.5) * (0.75 + 0.25 * power), b.in(0.35, 0.8), (0.55 + 2.4 * Math.pow(b.next(), 2.6)) * (0.85 + 0.15 * power),
                    b.in(0.75, 1.25), b.in(13, 26), SMOKE, k * k * 4.5, b.in(1.2, 4.6) * (0.6 + 0.4 * power));
        }
        // steam boiling over the walls of the trench
        for (int i = 0; i < 170 * power; i++) {
            int s = b.next() < 0.62 ? 1 : -1;
            b.add(b.in(-8, 8), 20.2, s * b.in(4.3, 5.4), b.in(ig, f + 1.4), b.in(-4, 4), b.in(0, 4), s * b.in(7, 19),
                    b.in(1.8, 3.6), b.in(0.3, 0.6), b.in(0.6, 1.5), 1.1, b.in(9, 17), STEAM, 0, b.in(0.4, 2));
        }
        if (!g.quick()) {
            deluge(b, g, ig, f);
        }
        slabs(b, ig, 0, SHIP_RADIUS + 2, PAD + 60, 330 * g.level.ship(), 112);
        if (g.boosters) {
            slabs(b, ig, BX, BOOSTER_RADIUS + 2, PAD + 48, 390 * g.level.boost(), 66);
            slabs(b, ig, -BX, BOOSTER_RADIUS + 2, PAD + 48, 390 * g.level.boost(), 66);
        }
        for (int i = 0; i < 150 * power; i++) {
            double a = b.in(0, 6.283);
            b.add(Math.sin(a) * (SHIP_RADIUS + 3) / 16, b.in(24.6, 33), Math.cos(a) * (SHIP_RADIUS + 3) / 16, b.in(ig + 0.05, ig + 1), Math.sin(a) * 3, b.in(-4, -1), Math.cos(a) * 3,
                    b.in(0.8, 2), 0.5, b.in(1, 2), 1, 2, STEAM, 0, 0);
        }
        // hoses let go in a breath of cold gas
        for (int i = 0; i < 130; i++) {
            int s = i % 2 == 0 ? -1 : 1;
            b.add(s * 1.31, HOSE_Y / 16, -2.9, ig - (g.quick() ? 1.2 : 2.6) + b.in(0, 0.8), s * b.in(1, 6), b.in(-3, 2), b.in(-4, 3),
                    b.in(0.8, 1.8), 0.25, b.in(0.9, 1.9), 1.6, 2, STEAM, 0, 0);
        }
        trail(b, pose, g, power);
        if (g.boosters) {
            separation(b, pose, g, power);
            boosterReturn(b, pose, g, 1);
            boosterReturn(b, pose, g, -1);
        }
        shipReturn(b, pose, g);
        // the trench steams while it cools, a few embers rise
        for (int i = 0; i < 220 * Math.min(1, power); i++) {
            double t = f + 2 + (g.quick() ? 4 : 7) * Math.pow(b.next(), 1.5);
            int s = b.next() < 0.5 ? 1 : -1;
            if (b.next() < 0.2) {
                b.add(s * b.in(1, 8), 18.5, b.in(-3, 3), t, b.in(-1, 1), b.in(1.5, 4), b.in(-1, 1), b.in(1, 2.8), 0.12, 0.05, 0.4, -0.5, SPARK, 0, 0);
            } else {
                b.add(s * b.in(1, 9), 19, b.in(-3.4, 3.4), t, s * b.in(0, 1.5), b.in(0.8, 2.6), b.in(-0.8, 0.8), b.in(1.6, 3.4), 0.25, b.in(0.5, 1.25), 0.5, -0.6, STEAM, 0, 0);
            }
        }
        return b.build(cap);
    }

    /** Seconds the cold breath of the resting rocket takes to repeat. */
    public static final float REST_LOOP = 8;
    private static final float[] NOTHING = new float[RocketSite.STANDS.size()];

    /** Cold vapour of the full tanks, looped; each puff shows once the vent is open further than its seed. */
    public static RocketSmoke resting(RocketSite.Level level, int cap) {
        Bank b = new Bank(5);
        double neck = (PAD + 194 + level.top()) / 16, shoulder = (PAD + 208 + Math.max(0, level.top())) / 16;
        double share = cap / 9000.0;
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 170 * share; i++) {
                b.add(s * SHIP_RADIUS * 0.76 / 16, neck, SHIP_RADIUS * 0.72 / 16, b.in(0, 8), s * b.in(1.6, 4), b.in(-0.6, 0.6), b.in(1, 3), b.in(1.6, 3.2), 0.14, b.in(0.45, 1), 1.2, 2.2, STEAM, 0, 0.3);
                b.add(s * b.in(7.8, 8.8), 17.4, b.in(-3.4, 3.4), b.in(0, 8), s * b.in(0.8, 2.6), 0, b.in(-0.6, 0.6), b.in(3, 6), 0.25, b.in(0.55, 1.2), 0.7, 1.5, STEAM, b.in(0, 0.4), 0.3);
            }
            for (int i = 0; level.boosters() && i < 130 * share; i++) {
                b.add(s * (BX + BOOSTER_RADIUS) / 16, shoulder, 0.2, b.in(0, 8), s * b.in(1.6, 3.8), b.in(-0.5, 0.5), b.in(-1, 1.6), b.in(1.4, 3), 0.12, b.in(0.4, 0.95), 1.2, 2.4, STEAM, 0, 0.3);
            }
            for (int i = 0; i < 55 * share; i++) {
                b.add(s * 5.75, 11.2, -12.3, b.in(0, 8), b.in(-0.5, 0.5), b.in(1, 2.4), b.in(-0.5, 0.5), b.in(1.2, 2.4), 0.14, b.in(0.4, 0.8), 0.7, 0.01, STEAM, 0, 0.3);
                b.add(s * 1.375, HOSE_Y / 16 - 0.25, -2.8, b.in(0, 8), s * b.in(0.2, 1), b.in(-1.4, -0.4), b.in(-0.8, 0.4), b.in(1, 2), 0.15, b.in(0.5, 0.9), 0.8, 1, STEAM, 0, 0.3);
            }
        }
        return b.build(Integer.MAX_VALUE);
    }

    private static void deluge(Bank b, Timing g, double ig, double f) {
        for (int i = 0; i < 3600; i++) {
            int s = b.next() < 0.5 ? 1 : -1;
            if (b.next() < 0.4) {
                b.add(s * 8.6, 17.4, b.in(-3.4, 3.4), b.in(ig - 1.9, f + 2.4), s * b.in(2.5, 5), b.in(-0.5, 0.5), 0, 1.6, 0.3, 0.26, 0.1, 22, WATER, 0, 0);
            } else {
                b.add(b.in(-8, 8), 20, s * 3.7, b.in(ig - 2.2, f + 1.6), b.in(-0.6, 0.6), b.in(0, 2), -s * b.in(3, 7), 0.75, 0.24, 0.16, 0.1, 20, WATER, 17, 0);
            }
        }
        for (int i = 0; i < 420; i++) {
            int s = b.next() < 0.5 ? 1 : -1;
            b.add(s * b.in(8, 13), 0.2, b.in(-5, 5), b.in(ig - 1.2, f + 1), s * b.in(1, 5), b.in(0.5, 3), b.in(-3, 3), b.in(0.8, 1.8), 0.3, b.in(0.8, 1.6), 1.5, 0.5, STEAM, 0, 0);
            double x = (i % 3 == 0 || !g.boosters ? 0 : i % 3 == 1 ? 5.5 : -5.5) + s * 2.2;
            b.add(x, 20.3, b.in(-0.4, 0.4), b.in(ig - 1.2, ig + 0.25), -s * b.in(5, 13), b.in(-1, 3), b.in(-3, 3), b.in(0.25, 0.6), 0.13, 0.05, 0.5, 16, SPARK, 17.6, 0);
        }
    }

    /** Frost breaks off in slabs when the engines light. */
    private static void slabs(Bank b, double ig, double x, double radius, double y0, double height, int n) {
        for (int i = 0; i < n; i++) {
            double a = b.in(0, 6.283);
            b.add((x + Math.sin(a) * radius) / 16, (y0 + height * b.next()) / 16, Math.cos(a) * radius / 16, ig + 0.1 + Math.pow(b.next(), 1.6) * 2.4,
                    Math.sin(a) * b.in(0.6, 2.4), b.in(-1, 0.4), Math.cos(a) * b.in(0.6, 2.4), b.in(1.6, 3.2), b.in(0.25, 0.75), b.in(0.2, 0.5), 0.15, 21, ICE, 0, 0);
        }
    }

    /** Equal steps of height, so the trail stays dense while the rocket speeds up. */
    private static void trail(Bank b, RocketPose pose, Timing g, double power) {
        double[] p = new double[3], last = null;
        double done = 0, step = 0.05 / Math.min(1.2, power + 0.2), f = g.liftoff;
        for (double t = f; t < f + 9; t += 0.01) {
            RocketMotion.launch(pose, g, t, NOTHING);
            double y = pose.get(RocketBone.SHIP, RocketPose.Y);
            place(pose, RocketBone.SHIP, 0, PAD - 70 - 105 * RocketMotion.linear(y, 500, 2000), 0, p);
            if (last != null) {
                done += Math.sqrt((p[0] - last[0]) * (p[0] - last[0]) + (p[1] - last[1]) * (p[1] - last[1]) + (p[2] - last[2]) * (p[2] - last[2]));
            }
            last = p.clone();
            double high = (p[1] - 20) / 250, far = Math.min(1, high), dense = step * (1 + high * 3.2) * (t < g.separation ? 1 : 1.8);
            while (done > dense) {
                done -= dense;
                double x = g.boosters && t < g.separation ? ((int) (b.next() * 3) - 1) * BX / 16 : 0, w = 0.8 + high * 2;
                b.add(p[0] + x + b.in(-w, w), p[1] - b.in(0, 1.5), p[2] + b.in(-w, w), t + b.in(0, 0.05),
                        b.in(-2, 2), b.in(-9, -2) * (1 - far), b.in(-2, 2), g.boosters ? b.in(4, 7) + 15 * far * b.next() : b.in(2.2, 4),
                        b.in(0.5, 1) * (1 + high), b.in(1.1, 2.3) * (1 + high * 1.5), 0.9, -0.03, TRAIL, 0, 0);
            }
        }
    }

    private static void separation(Bank b, RocketPose pose, Timing g, double power) {
        double[] p = new double[3];
        RocketMotion.launch(pose, g, g.separation, NOTHING);
        place(pose, RocketBone.SHIP, 0, PAD, 0, p);
        for (int i = 0; i < 420 * power; i++) {
            double a = b.in(0, 6.283), v = b.in(10, 40);
            b.add(p[0] + b.in(-3, 3), p[1] + b.in(0, 14), p[2] + b.in(-3, 3), g.separation + b.in(0, 0.35), Math.sin(a) * v, b.in(-14, 30), Math.cos(a) * v,
                    b.in(0.9, 2.4), b.in(0.6, 1.2), b.in(1.2, 2.8), 1.2, 0, STEAM, 0, 0);
        }
    }

    private static void boosterReturn(Bank b, RocketPose pose, Timing g, int side) {
        double caught = g.boostersCaught + (side > 0 ? 0 : 0.45), burn = caught - RocketMotion.WARM, sep = g.separation;
        jet(b, pose, g, side, 190, sep + RocketMotion.BOOST[0], sep + RocketMotion.BOOST[1] - 0.1, PAD - 40, 26, 3.5, 1.1, 3.6, TRAIL, 0.8, 1.4);
        // the gas leaves opposite to the way the nose goes: away from the ship, into the flip, out of it
        coldGas(b, pose, g, side, 130, sep + 0.05, 1.1, -side);
        coldGas(b, pose, g, side, 80, sep + RocketMotion.FLIP[0], 1.1, side);
        coldGas(b, pose, g, side, 80, sep + RocketMotion.FLIP[1] - 1.2, 1.1, -side);
        jet(b, pose, g, side, 1000, burn, caught - 3, PAD - 130, 20, 1.5, 0.5, 1.9, TRAIL, 0.6, 0.3);
        jet(b, pose, g, side, 300, caught - 3, caught, PAD - 110, 24, 1.3, 0.45, 1.2, TRAIL, 0.6, 0.6);
        jet(b, pose, g, side, 220, burn, caught, PAD - 60, 30, 0.35, 0.9, 0.3, FIRE, 0.5, 0.3);
        // the clamps lock: a short breath and a few sparks between the booster and the ship, at both heights
        double lock = g.hugTo + (side > 0 ? 0 : 1.8) + 1.3;
        for (double height : new double[] {PAD + 66, GRIP + g.level.top() + 14}) {
            for (int i = 0; i < 80; i++) {
                double a = b.in(0, 6.283);
                boolean hot = i % 2 == 0;
                b.add(side * (SHIP_RADIUS + 3) / 16, (height + g.level.lift()) / 16, 0.5, lock + b.in(0, 0.2), b.in(-0.6, 0.6), Math.sin(a) * b.in(1, 4), Math.abs(Math.cos(a)) * b.in(2, 7),
                        hot ? b.in(0.4, 0.9) : b.in(0.6, 1.2), hot ? 0.2 : 0.22, hot ? 0.05 : b.in(0.4, 0.8), hot ? 0.4 : 1.6, hot ? 14 : 0.01, hot ? SPARK : STEAM, 0, 0);
            }
        }
        double[] home = RocketMotion.onArm(side, 1, g.level.lift());
        sparks(b, 90, (side * BX + home[0]) / 16, (GRIP + Math.max(0, g.level.top()) + g.level.lift()) / 16 + 0.2, home[2] / 16, 1.9, caught - 0.04, 0.12);
    }

    /** Small thrusters beside the nose; {@code way} is the side of the booster they blow from. */
    private static void coldGas(Bank b, RocketPose pose, Timing g, int side, int n, double from, double lasts, int way) {
        RocketBone bone = side > 0 ? RocketBone.BOOSTER_R : RocketBone.BOOSTER_L;
        double[] p = new double[3], axis = new double[3], later = new double[3];
        double y = PAD + 300 + Math.max(0, g.level.top()), x = side * BX + way * BOOSTER_RADIUS;
        for (int i = 0; i < n; i++) {
            double t = from + lasts * b.next(), hard = b.in(9, 17) * 16 / BOOSTER_RADIUS;
            RocketMotion.launch(pose, g, t, NOTHING);
            place(pose, bone, x, y, 0, p);
            place(pose, bone, side * BX, y, 0, axis);
            RocketMotion.launch(pose, g, t + 0.05, NOTHING);
            place(pose, bone, x, y, 0, later);
            b.add(p[0], p[1], p[2], t, (p[0] - axis[0]) * hard + (later[0] - p[0]) * 20 + b.in(-1.2, 1.2), (p[1] - axis[1]) * hard + (later[1] - p[1]) * 20 + b.in(-1.2, 1.2),
                    (p[2] - axis[2]) * hard + (later[2] - p[2]) * 20 + b.in(-1.2, 1.2), b.in(0.35, 0.8), 0.22, b.in(0.8, 1.5), 1.6, 0, STEAM, 0, 0);
        }
    }

    /** Each puff is born with the speed of the booster plus the push of its jet, so it never falls into its own smoke. */
    private static void jet(Bank b, RocketPose pose, Timing g, int side, int n, double from, double to, double y, double speed, double life,
                            double s0, double s1, int kind, double spread, double drag) {
        RocketBone bone = side > 0 ? RocketBone.BOOSTER_R : RocketBone.BOOSTER_L;
        double[] p = new double[3], under = new double[3], later = new double[3];
        for (int i = 0; i < n; i++) {
            double t = b.in(from, to);
            RocketMotion.launch(pose, g, t, NOTHING);
            place(pose, bone, side * BX, y, 0, p);
            place(pose, bone, side * BX, y - 16, 0, under);
            RocketMotion.launch(pose, g, t + 0.05, NOTHING);
            place(pose, bone, side * BX, y, 0, later);
            double carried = drag < 1 ? 20 : 0;
            b.add(p[0] + b.in(-spread, spread), p[1], p[2] + b.in(-spread, spread), t,
                    (under[0] - p[0]) * speed * b.in(0.7, 1.2) + (later[0] - p[0]) * carried + b.in(-1.6, 1.6),
                    (under[1] - p[1]) * speed * b.in(0.7, 1.2) + (later[1] - p[1]) * carried + b.in(-1.6, 1.6),
                    (under[2] - p[2]) * speed * b.in(0.7, 1.2) + (later[2] - p[2]) * carried + b.in(-1.6, 1.6),
                    b.in(life * 0.6, life * 1.3), s0, s1 * b.in(0.7, 1.3), drag, 0.2, kind, 0, 1.4);
        }
    }

    private static void sparks(Bank b, int n, double x, double y, double z, double radius, double at, double during) {
        for (int i = 0; i < n; i++) {
            double a = b.in(0, 6.283);
            b.add(x + Math.sin(a) * radius, y, z + Math.cos(a) * radius, at + b.in(0, during), Math.sin(a) * b.in(2, 9), b.in(1, 7), Math.cos(a) * b.in(2, 9),
                    b.in(0.4, 1.1), 0.14, 0.05, 0.4, 19, SPARK, 0, 0);
        }
    }

    private static void shipReturn(Bank b, RocketPose pose, Timing g) {
        double[] p = new double[3], q = new double[3];
        double caught = g.shipCaught;
        for (int i = 0; i < 900; i++) {
            double t = caught - RocketMotion.SHIP_WARM + (RocketMotion.SHIP_WARM - 0.2) * b.next(), late = Math.max(0, t - caught + 3) / 3;
            RocketMotion.launch(pose, g, t, NOTHING);
            place(pose, RocketBone.SHIP, 0, PAD - 130, 0, p);
            RocketMotion.launch(pose, g, Math.min(caught, t + 0.05), NOTHING);
            place(pose, RocketBone.SHIP, 0, PAD - 130, 0, q);
            b.add(p[0] + b.in(-1, 1), p[1], p[2] + b.in(-1, 1), t, (q[0] - p[0]) * 20 + b.in(-2, 2), (q[1] - p[1]) * 20 - b.in(15, 26), (q[2] - p[2]) * 20 + b.in(-2, 2),
                    b.in(1, 2.1) * (1 - 0.3 * late), 0.8, b.in(1.4, 2.6) * (1 - 0.4 * late), 0.35, 0.2, TRAIL, 21, 1.6);
        }
        sparks(b, 110, 0, (PAD + 345 + g.level.top() + g.level.lift()) / 16, 0, 3.2, caught - 0.05, 0.15);
        for (int i = 0; i < 120; i++) {
            int s = i % 2 == 0 ? -1 : 1;
            b.add(s * b.in(1, 5), 21.2, b.in(-3, 3), g.seated() - 0.15 + b.in(0, 0.3), s * b.in(3, 9), b.in(0, 1.6), b.in(-5, 5),
                    b.in(0.8, 1.7), 0.25, b.in(0.6, 1.2), 1.6, 3, DUST, 17.6, 0);
        }
    }
}
