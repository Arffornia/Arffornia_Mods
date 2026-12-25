package fr.thegostsniperfr.arffornia.rocket;

import java.util.Arrays;
import static fr.thegostsniperfr.arffornia.rocket.RocketBone.*;

/**
 * Every pose of the rocket as a pure function of the seconds since the lever, so any client can join at any moment.
 * Ported from {@code c5_motion.mjs} (Arffornia_Assets, concepts/space-elevator-2) for every level of {@link RocketSite}, and
 * compared with it in {@code RocketMotionTest}. Lengths are model pixels, 16 per block; the pad is {@link #PAD} pixels up.
 */
public final class RocketMotion {
    public static final double PAD = 336, BX = 88, GRIP = PAD + 234;
    public static final double WARM = 11, SHIP_WARM = 10;
    /** Seconds after separation, from and to: the slow flip, the boost-back burn, upright again. The rest of the return is in {@link Flight}. */
    public static final double[] FLIP = {1.5, 5.3}, BOOST = {5.5, 8.5}, UPRIGHT = {8.6, 14.6};
    private static final double[] DIVERT = {1.8, 8.8}, PUSHED = {0, 1};
    private static final double PUSH = 9, LOW = 170, EDGE = 0.35;
    /** Radius of the ship and of a booster, as in {@code c5_spec.mjs}. */
    static final double SHIP_RADIUS = 44, BOOSTER_RADIUS = 26;
    /** How far a clamp and an open hand slide back. */
    private static final double CLAMP = (BX - SHIP_RADIUS - BOOSTER_RADIUS) / 3, FREE = -18;
    /** The crane loads the hold for this long before the lever. */
    public static final double LOADING = 36;
    private static final double GZ = -142, HX = 38, HZ = -88, LINK = 70, B = 16, RAD = Math.PI / 180;
    private static final double[] DOCK = {Math.atan2(BX - HX, -HZ), Math.hypot(BX - HX, HZ)};
    private static final double[] WIDE = {84 * RAD, 138};
    private static final double[] NEAR = {Math.atan2(BX + 30 - HX, -HZ), Math.hypot(BX + 30 - HX, HZ)};
    /** The lowest floor of the hold, before the level's own height. */
    public static final double HOLD_Y = PAD + 244;
    private static final double CTOP = GRIP + 135, TOWER = 1040, BOOM_Y = 1112, PARK_Z = 200, INSIDE = -24, TROLLEY_Z = GZ + 400;
    private static final double HOOK_REST = BOOM_Y - 116, ROPE_LENGTH = 100, SLING_LENGTH = 31, WHEEL_RATIO = 47.0 / 8;
    private static final double[] REST = solve(DOCK[0], DOCK[1]);

    /** The three sizes of flight: an ordinary delivery, a hard goal, a stage opened. */
    public enum Grade {
        ORDINARY(3.2, 2.0), GOAL(6.5, 4.9), STAGE(10.5, 8.7);

        private final double liftoff, ignition;

        Grade(double liftoff, double ignition) {
            this.liftoff = liftoff;
            this.ignition = ignition;
        }

        public Timing at(int level) {
            return TIMINGS[ordinal()][level];
        }
    }

    private static final Timing[][] TIMINGS = new Timing[Grade.values().length][RocketSite.LEVELS.size()];

    static {
        for (Grade grade : Grade.values()) {
            for (RocketSite.Level level : RocketSite.LEVELS) {
                TIMINGS[grade.ordinal()][level.index()] = new Timing(grade, level);
            }
        }
    }

    /** When everything happens, in seconds after the lever, for one size of flight from a site of one level. */
    public static final class Timing {
        /** When the arms bring the boosters in against the ship; the left one ends 1.8 s later. */
        public final double hugFrom, hugTo;
        public final Grade grade;
        public final RocketSite.Level level;
        public final double ignition, liftoff, separation, boostersCaught, shipCaught, end;
        /** Whether the boosters fly: a site without any has none to catch, an ordinary delivery leaves them on the tower. */
        public final boolean boosters;
        private final Flight[] flights = new Flight[2];
        final double lampsBack, downFrom, downTo, hosesFrom, hosesTo, fuelFrom, fuelTo;

        private Timing(Grade grade, RocketSite.Level level) {
            this.grade = grade;
            this.level = level;
            liftoff = grade.liftoff;
            ignition = grade.ignition;
            separation = liftoff + 5;
            boosters = level.boosters() && grade != Grade.ORDINARY;
            if (boosters) {
                lampsBack = boostersCaught = liftoff + 32;
                shipCaught = liftoff + 144;
                hugFrom = liftoff + 147;
                hugTo = liftoff + 161;
                downFrom = liftoff + 169;
                downTo = liftoff + 201;
                hosesFrom = liftoff + 205;
                hosesTo = fuelFrom = liftoff + 209;
                fuelTo = liftoff + 300;
                end = liftoff + 310;
                return;
            }
            boostersCaught = hugFrom = hugTo = Double.POSITIVE_INFINITY;
            if (grade == Grade.ORDINARY) {
                lampsBack = liftoff + 4;
                shipCaught = 46;
                downFrom = 49;
                downTo = 59;
                hosesFrom = 60;
                hosesTo = fuelFrom = 62.5;
                fuelTo = 70;
                end = 73;
            } else {
                lampsBack = liftoff + 10;
                shipCaught = liftoff + 80;
                downFrom = liftoff + 84;
                downTo = liftoff + 101;
                hosesFrom = liftoff + 103;
                hosesTo = fuelFrom = liftoff + 106;
                fuelTo = liftoff + 139;
                end = liftoff + 145;
            }
        }

        /** The way home of the right (1) or the left (-1) booster. */
        public Flight flight(int side) {
            int i = side > 0 ? 0 : 1;
            if (flights[i] == null) {
                flights[i] = new Flight(this, side);
            }
            return flights[i];
        }

        public double seated() {
            return downTo;
        }

        public double refuel() {
            return fuelFrom;
        }

        public double refuelled() {
            return fuelTo;
        }

        public double lowering() {
            return downFrom;
        }

        /** An ordinary delivery is short all the way: less shaking, a smaller fire. */
        boolean quick() {
            return grade == Grade.ORDINARY;
        }
    }

    private static final float[] FULL = new float[RocketSite.STANDS.size()];

    static {
        Arrays.fill(FULL, 1);
    }

    private RocketMotion() {
    }

    // ------------------------------------------------------------------ curves

    static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }

    public static double ramp(double t, double a, double b) {
        double v = clamp((t - a) / (b - a));
        return v * v * (3 - 2 * v);
    }

    public static double linear(double t, double a, double b) {
        return clamp((t - a) / (b - a));
    }

    public static double mix(double a, double b, double u) {
        return a + (b - a) * u;
    }

    // ------------------------------------------------------------------ flight

    private static double climb(Timing g, double u) {
        if (u <= 0) {
            return 0;
        }
        return (!g.quick() ? 3 * u * u + 0.9 * u * u * u : 3.8 * u * u + 1.5 * u * u * u) * B;
    }

    private static double drift(double u) {
        return 0.35 * Math.pow(Math.max(0, u - 1.6), 2.6) * B;
    }

    private static double lean(Timing g, double u) {
        if (u <= 0.1) {
            return 0;
        }
        double dy = climb(g, u + 0.05) - climb(g, u);
        double dz = drift(u + 0.05) - drift(u);
        return Math.atan2(dz, dy) / RAD * ramp(u, 1.2, 2.4);
    }

    /** Shoulder and elbow angles for a hand at an angle and a distance from the shoulder. */
    private static double[] solve(double angle, double distance) {
        double bend = Math.acos(Math.min(1, distance / (2 * LINK)));
        return new double[] {angle + bend, angle - bend};
    }

    private static double[] hand(double open) {
        double[] a = open > 0.3 ? NEAR : DOCK;
        double[] b = open > 0.3 ? WIDE : NEAR;
        double u = open > 0.3 ? (open - 0.3) / 0.7 : open / 0.3;
        return solve(mix(a[0], b[0], u), mix(a[1], b[1], u));
    }

    /** Where an arm holds a booster, relative to its docked place. The hand turns round the collar: the booster never turns. */
    static double[] onArm(int side, double open, double dy) {
        double[] q = hand(open);
        return new double[] {side * (HX + LINK * (Math.sin(q[0]) + Math.sin(q[1])) - BX), dy,
                HZ + LINK * (Math.cos(q[0]) + Math.cos(q[1]))};
    }

    private static double sag(double t, double caught, double px) {
        return t > caught ? -px * Math.exp(-(t - caught) * 1.5) * Math.sin((t - caught) * 7) * ramp(t, caught, caught + 0.4) : 0;
    }

    private static double late(int side) {
        return side > 0 ? 0 : 0.45;
    }

    private static double carriageHeight(Timing g, double t) {
        double y = g.level.lift() * (ramp(t, g.liftoff + 5.5, g.liftoff + 15) - ramp(t, g.downFrom, g.downTo)) + sag(t, g.shipCaught, 7);
        return g.boosters ? y + sag(t, g.boostersCaught, 5) + sag(t, g.boostersCaught + 0.45, 5) : y;
    }

    private static double armOpen(Timing g, double t, int side) {
        double from = g.boosters ? g.hugFrom + late(side) * 4 : g.downTo + 0.2;
        double to = g.boosters ? g.hugTo + late(side) * 4 : g.downTo + 3;
        return ramp(t, g.liftoff - 3, g.liftoff - 0.8) - ramp(t, from, to);
    }

    /** When the tower catches the right (1) or the left (-1) booster. */
    public static double caught(Timing g, int side) {
        return g.boostersCaught + late(side);
    }

    /** 1 while a hand holds its booster: from the catch until the clamps of the ship have both. On the pad the hands stay open. */
    private static double holds(Timing g, int side, double t, double early, double closed, double late, double opened) {
        double c = caught(g, side), docked = g.hugTo + late(-1) * 4;
        return g.boosters ? ramp(t, c - early, c - closed) - ramp(t, docked + late, docked + opened) : 0;
    }

    /** @param open the claw, {@code back} how far the hand is slid back, {@code loose} the clamps between booster and ship */
    private static void hands(RocketPose o, int side, double open, double back, double loose) {
        boolean left = side < 0;
        o.turn(left ? CLAW_LA : CLAW_RA, 0, 46 * open, 0);
        o.turn(left ? CLAW_LB : CLAW_RB, 0, -46 * open, 0);
        o.move(left ? HEAD_L : HEAD_R, 0, 0, FREE * back);
        o.move(left ? CLAMP_L0 : CLAMP_R0, side * CLAMP * loose, 0, 0);
        o.move(left ? CLAMP_L1 : CLAMP_R1, side * CLAMP * loose, 0, 0);
    }

    private static double brake(double t, double caught, double warm, double low) {
        return low * B * Math.pow(1 - linear(t, caught - warm, caught), 2.25);
    }

    // A movement that gathers speed, holds it, and gives it back: how far it has gone (0 to 1), the sum of that since it began, and its speed.
    private static double eased(double u) {
        if (u > 0.5) {
            return 1 - eased(1 - u);
        }
        double s = clamp(u / EDGE);
        return (EDGE * (s * s * s - s * s * s * s / 2) + Math.max(0, u - EDGE)) / (1 - EDGE);
    }

    private static double summed(double u) {
        if (u > 0.5) {
            return u - 0.5 + summed(1 - u);
        }
        double s = clamp(u / EDGE), w = Math.max(0, u - EDGE), s4 = s * s * s * s;
        return (EDGE * EDGE * (s4 / 4 - s4 * s / 10) + (EDGE * w + w * w) / 2) / (1 - EDGE);
    }

    private static double turned(double t, double from, double to) {
        return eased((t - from) / (to - from));
    }

    private static double carried(double t, double[] w) {
        return (w[1] - w[0]) * summed((t - w[0]) / (w[1] - w[0]));
    }

    private static double push(double t, double[] w) {
        return ramp(Math.min(t - w[0], w[1] - t) / (EDGE * (w[1] - w[0])), 0, 1);
    }

    private static double middle(double[] w) {
        return (w[0] + w[1]) / 2;
    }

    /** One horizontal direction of the way home, in blocks a second: the speed at separation, the push off the ship, the boost-back, and all of it given back over the arm. */
    private record Side(double from, double first, double own, double back, double home) {
        static Side of(double from, double first, double own, double to, double[] land) {
            double back = (to - from - first * middle(land) - own * (middle(land) - middle(PUSHED))) / (middle(land) - middle(BOOST));
            return new Side(from, first, own, back, first + own + back);
        }

        double at(double v, double[] land) {
            return from + first * v + own * carried(v, PUSHED) + back * carried(v, BOOST) - home * carried(v, land);
        }
    }

    /**
     * The way home of one booster, in blocks and seconds after separation. Up and down: gravity and a drag in proportion to
     * the speed, chosen so that it meets the landing burn at its height and speed.
     */
    public static final class Flight {
        /** When the landing burn starts, and the height of the centre of mass over the foot in pixels. */
        public final double burn, heart;
        /** Horizontal direction the boost-back pushes in. */
        public final double backX, backZ;
        final double tilt, y0, v0, drag, end, gravity;
        final double[] land;
        final Side x, z;

        private Flight(Timing g, int side) {
            double us = g.separation - g.liftoff, step = 1e-4;
            heart = 0.6 * (GRIP - PAD + Math.max(0, g.level.top()));
            tilt = lean(g, us);
            burn = g.boostersCaught + late(side) - WARM - g.separation;
            land = new double[] {DIVERT[0] + burn, DIVERT[1] + burn};
            y0 = (climb(g, us) + heart * (Math.cos(tilt * RAD) - 1)) / B;
            v0 = (climb(g, us + step) - climb(g, us - step)) / (2 * step) / B;
            double speed = 2.25 * LOW / WARM, rise = g.level.lift() / B + LOW - y0, low = 0.05, high = 1, d = 0, last = 0;
            for (int i = 0; i < 50; i++) {
                d = (low + high) / 2;
                double e = Math.exp(-d * burn);
                last = (speed + v0 * e) / (1 - e);
                if ((v0 + last) * (1 - e) / d - last * burn > rise) {
                    low = d;
                } else {
                    high = d;
                }
            }
            drag = d;
            end = last;
            gravity = d * last;
            double[] hold = onArm(side, 1, 0);
            x = Side.of(0, 0, side * PUSH, hold[0] / B, land);
            z = Side.of((drift(us) + heart * Math.sin(tilt * RAD)) / B, (drift(us + step) - drift(us - step)) / (2 * step) / B, 0, hold[2] / B, land);
            double far = Math.hypot(x.back, z.back);
            backX = x.back / far;
            backZ = z.back / far;
        }
    }

    /** Worked out for the centre of mass; the foot follows from where the nose points. The nose moves in one upright plane, so the booster never rolls. */
    private static void boosterFlight(RocketPose o, RocketBone bone, Timing g, int side, double t) {
        double u = t - g.liftoff, v = t - g.separation;
        if (v < 0) {
            o.move(bone, 0, climb(g, u), drift(u));
            o.turn(bone, lean(g, u), 0, 0);
            return;
        }
        Flight f = g.flight(side);
        double y = v < f.burn ? f.y0 + (f.v0 + f.end) * (1 - Math.exp(-f.drag * v)) / f.drag - f.end * v
                : (g.level.lift() + brake(t, g.boostersCaught + late(side), WARM, LOW)) / B;
        double upright = turned(v, UPRIGHT[0], UPRIGHT[1]), flip = 90 * (turned(v, FLIP[0], FLIP[1]) - upright);
        double glide = -(upright - turned(v, f.burn - 2.4, f.burn + 0.4)) / f.end / RAD;
        // The landing burn leans only as much as it has to push sideways.
        double lift = f.gravity + 2.25 * 1.25 * LOW / (WARM * WARM) * Math.pow(1 - linear(v, f.burn, f.burn + WARM), 0.25);
        double steer = -push(v, f.land) / ((1 - EDGE) * (f.land[1] - f.land[0])) / lift, sway = 0.7 * (ramp(v, 11, 13) - ramp(v, f.burn + 6, f.burn + 8.5));
        double tx = flip * f.backX + glide * f.x.home + Math.atan(steer * f.x.home) / RAD + sway * Math.sin(v * 1.9 + (side > 0 ? 'r' : 'l'));
        double tz = flip * f.backZ + glide * f.z.home + Math.atan(steer * f.z.home) / RAD + sway * Math.sin(v * 1.5) + f.tilt * (1 - turned(v, 0, 2.4));
        // The turn that brings an upright nose to that lean, as the z-y-x angles of a bone.
        double angle = Math.hypot(tx, tz) * RAD, n = angle < 1e-9 ? 0 : Math.sin(angle) / angle * RAD, nx = tx * n, ny = Math.cos(angle), nz = tz * n, w = 1 / (1 + ny);
        o.move(bone, f.x.at(v, f.land) * B - f.heart * nx, y * B - f.heart * (ny - 1), f.z.at(v, f.land) * B - f.heart * nz);
        o.turn(bone, Math.atan2(nz, 1 - w * nz * nz) / RAD, Math.asin(w * nz * nx) / RAD, Math.atan2(-nx, 1 - w * nx * nx) / RAD);
    }

    private static void shipFlight(RocketPose o, Timing g, double t, double held) {
        double u = t - g.liftoff, low = 200, burn = g.shipCaught - SHIP_WARM, fall = 8, speed = 2.25 * low * B / SHIP_WARM;
        if (u <= 0) {
            return;
        }
        if (u < 10) {
            o.move(SHIP, 0, climb(g, u), drift(u));
            o.turn(SHIP, lean(g, u), 0, 0);
        } else if (t < burn - fall) {
            o.move(SHIP, 0, 14000, 0);
            o.show(SHIP, false);
        } else if (t >= g.shipCaught) {
            o.move(SHIP, 0, held, 0);
        } else {
            double y = g.level.lift() + (t < burn ? low * B + (burn - t) * speed : brake(t, g.shipCaught, SHIP_WARM, low));
            double belly = -76 * (1 - ramp(t, burn - 0.6, burn + 1.9)) + 6 * (ramp(t, burn + 1.2, burn + 2.3) - ramp(t, burn + 2.6, burn + 4.6));
            o.move(SHIP, 9 * Math.sin((t - burn) * 1.1) * (1 - ramp(t, burn + 1, g.shipCaught - 4.5)), y, 46 * B * (1 - ramp(t, burn - fall, burn + 5)));
            o.turn(SHIP, belly, 0, 0);
        }
    }

    // ------------------------------------------------------------------ tower and quay

    private static void crane(RocketPose o, RocketSite.Level level, double up, double hookY, double z, double slew, double twist, double swing) {
        double d = hookY - HOOK_REST - level.tow();
        o.turn(SLEW, 0, slew, 0);
        o.turn(BOOM, -82 * up, 0, 0);
        o.move(TROLLEY, 0, 0, z - TROLLEY_Z);
        o.turn(HANG, 82 * up, 0, 0);
        o.move(HOOK, 0, d, 0);
        o.turn(HOOK, swing, twist, 0);
        o.turn(ROPE, swing * 0.2, 0, 0);
        o.height(ROPE, Math.max(0.05, (ROPE_LENGTH - d) / ROPE_LENGTH));
    }

    /** Each stand fills on its own: a unit is a third of what it asks for, and slides out through its curtain. */
    private static void stands(RocketPose o, RocketSite.Level level, float[] shares) {
        for (int i = 0; i < RocketSite.STANDS.size(); i++) {
            boolean used = level.stands().contains(i);
            o.show(PAL0.then(i), used);
            for (int j = 0; j < 3; j++) {
                double d = clamp(shares[i]) * 3 - j, u = d >= 0.999 ? 1 : ramp(d, 0.05, 0.75);
                o.move(UNIT0_0.then(i * 3 + j), 0, 0, INSIDE * (1 - u));
                o.show(UNIT0_0.then(i * 3 + j), used && d > 0.02);
                o.turn(CUR0_0.then(i * 3 + j), -84 * (d >= 1 ? 0 : ramp(d, 0, 0.1) - ramp(d, 0.62, 0.8)), 0, 0);
            }
        }
    }

    /** The same share on every stand of the level, unit by unit from stand to stand, as the concept page fills them. */
    public static float[] even(RocketSite.Level level, double share) {
        float[] shares = new float[RocketSite.STANDS.size()];
        int count = level.stands().size();
        double n = clamp(share) * count * 3;
        for (int q = 0; q < count; q++) {
            for (int j = 0; j < 3; j++) {
                shares[level.stands().get(q)] += (float) (clamp(n - (j * count + q)) / 3);
            }
        }
        return shares;
    }

    private static double whole(RocketSite.Level level, float[] shares) {
        double sum = 0;
        for (int stand : level.stands()) {
            sum += shares[stand];
        }
        return sum / level.stands().size();
    }

    private static void tower(RocketPose o, RocketSite.Level level, double dy, double openLeft, double openRight) {
        double length = TOWER + 12 - CTOP, y = level.top() + dy;
        o.move(CARRIAGE, 0, y, 0);
        if (!level.boosters()) {
            o.show(BOOSTER_L, false);
            o.show(BOOSTER_R, false);
        }
        for (int side = -1; side <= 1; side += 2) {
            boolean left = side < 0;
            double[] q = hand(left ? openLeft : openRight);
            if (level.boosters()) {
                hands(o, side, 1, 1, 0);
            }
            o.height(left ? CABLE_L : CABLE_R, (length + level.tow() - y) / length);
            o.turn(left ? ARM_L : ARM_R, 0, side * (q[0] - REST[0]) / RAD, 0);
            o.turn(left ? FORE_L : FORE_R, 0, side * (q[1] - q[0] - REST[1] + REST[0]) / RAD, 0);
        }
        o.move(COUNTERWEIGHT, 0, -dy, 0);
        o.turn(WINCH, dy / 10 / RAD, 0, 0);
    }

    private static void cradle(RocketPose o, double u) {
        o.turn(JAW_L, 0, -58 * ramp(u, 0, 0.85), 0);
        o.turn(JAW_R, 0, 58 * ramp(u, 0, 0.85), 0);
        o.turn(FINGER_L, 0, -52 * ramp(u, 0.15, 1), 0);
        o.turn(FINGER_R, 0, 52 * ramp(u, 0.15, 1), 0);
    }

    private static void frost(RocketPose o, RocketSite.Level level, double ship, double booster, double tank) {
        o.height(FROST_SHIP, ship * level.ship());
        o.height(FROST_L, booster * level.boost());
        o.height(FROST_R, booster * level.boost());
        o.height(FROST_TL, tank);
        o.height(FROST_TR, tank);
    }

    private static void soot(RocketPose o, boolean flown) {
        o.show(SOOT_SHIP, false);
        o.show(SOOT_L, flown);
        o.show(SOOT_R, flown);
        o.show(SOOT2_L, flown);
        o.show(SOOT2_R, flown);
    }

    /** At rest: {@code shares} is what each stand holds of the goal, {@code load} the crane's work once it is all there. */
    static void idle(RocketPose o, RocketSite.Level level, float[] shares, double time, double load) {
        o.reset();
        int trips = level.stands().size();
        double f = whole(level, shares), k = clamp(load), n = k * trips;
        int i = Math.min(trips - 1, (int) Math.floor(n + 1e-6));
        boolean done = k >= 0.9999, busy = k > 0.0005 && !done;
        double u = busy ? n - i : 0;
        tower(o, level, 0, 0, 0);
        cradle(o, 0);
        stands(o, level, shares);
        for (int q = 0; q < trips; q++) {
            o.show(PAL0.then(level.stands().get(q)), q >= (done ? trips : busy ? i : 0));
        }
        if (busy) {
            int id = level.stands().get(i);
            RocketSite.Stand stand = RocketSite.STANDS.get(id);
            double at = 74, low = 6 + SLING_LENGTH, high = HOOK_REST + 46 + level.tow(), row = HOLD_Y + level.top() + id * 24 + 26;
            double sx = stand.x(), sz = stand.z(), angle = Math.atan2(sx, sz - GZ) / RAD, reach = GZ + Math.hypot(sx, sz - GZ);
            double y = u < 0.3 ? mix(high, low, ramp(u, 0.08, 0.29)) : u < 0.9 ? mix(low, row, ramp(u, 0.33, 0.62)) : mix(row, high, ramp(u, 0.93, 1));
            double z = u < 0.3 ? mix(i > 0 ? at : PARK_Z, reach, ramp(u, 0, 0.1)) : mix(reach, at, ramp(u, 0.64, 0.82));
            double turned = ramp(u, 0, 0.1) - ramp(u, 0.46, 0.63), slew = angle * turned, yaw = stand.yaw() * turned;
            crane(o, level, 0, y, z, slew, yaw - slew, 0);
            // The empty pallet is gone before the hook parks, or it would jump back to its stand at the launch.
            boolean grab = u >= 0.31, gone = u >= 0.99;
            o.show(SLING, grab && !gone);
            if (grab) {
                double q = slew * RAD, d = z - GZ;
                o.move(PAL0.then(id), d * Math.sin(q) - sx, y - low, GZ + d * Math.cos(q) - sz);
                o.turn(PAL0.then(id), 0, yaw - stand.yaw(), 0);
                o.show(PAL0.then(id), !gone);
            }
            // At the door the goods slide off the pallet, which the crane then takes away empty.
            for (int unit = 0; unit < 3 && u >= 0.86; unit++) {
                o.show(UNIT0_0.then(id * 3 + unit), false);
            }
        } else {
            crane(o, level, 0, HOOK_REST + 46 + level.tow(), done ? 74 : PARK_Z, 0, 0, Math.sin(time * 0.9) * 0.5);
            o.show(SLING, false);
        }
        for (int c = 0; c < 12; c++) {
            int r = level.stands().indexOf(c / 3);
            boolean here = r >= 0 && (done || r < i || r == i && u >= 0.86);
            o.move(LOAD0.then(c), 0, 0, here && r == i && !done ? 56.5 * (1 - ramp(u, 0.86, 0.94)) : 0);
            o.show(LOAD0.then(c), here);
        }
        double open = 1 - ramp(k, 0.99, 0.9999);
        o.turn(DOOR_R, 0, 112 * open, 0);
        o.turn(DOOR_L, 0, -112 * open, 0);
        soot(o, false);
        frost(o, level, linear(f, 0.02, 1), 0.96, 0.95 - 0.55 * f);
        o.ready = done;
        o.vent = (float) (ramp(f, 0, 0.05) * (0.25 + 0.75 * f));
        o.work = busy ? 1 : 0.35F;
    }

    static void launch(RocketPose o, Timing g, double t, float[] shares) {
        o.reset();
        RocketSite.Level level = g.level;
        double next = whole(level, shares);
        double f = g.liftoff, ig = g.ignition, held = carriageHeight(g, t), openL = armOpen(g, t, -1), openR = armOpen(g, t, 1);
        boolean quick = g.quick();
        tower(o, level, held, openL, openR);
        cradle(o, ramp(t, f - 2, f - 0.7) - ramp(t, f + 8.6, f + 10.4) + ramp(t, g.shipCaught - 9, g.shipCaught - 7) - ramp(t, g.shipCaught - 1.1, g.shipCaught));
        double up = ramp(t, quick ? 0.25 : f - 6, quick ? 1.95 : f - 3.2) - ramp(t, g.downTo + 3, g.downTo + 7);
        double turned = ramp(t, f + 6, f + 12) - ramp(t, g.downTo - 6, g.downTo + 1);
        crane(o, level, up, HOOK_REST + 46 + level.tow(), mix(74, PARK_Z, ramp(t, g.shipCaught, g.shipCaught + 2)), 0, 0, 0);
        o.turn(SLEW, 0, -180 * turned, 0);
        o.show(SLING, false);
        stands(o, level, shares);
        for (int c = 0; c < 12; c++) {
            o.show(LOAD0.then(c), t < f + 20 && level.stands().contains(c / 3));
        }
        double open = ramp(t, g.end - 1.3, g.end - 0.1);
        o.turn(DOOR_R, 0, 112 * open, 0);
        o.turn(DOOR_L, 0, -112 * open, 0);
        double h0 = ig - (quick ? 1.2 : 2.6), hose = 70 * (ramp(t, h0, h0 + (quick ? 0.9 : 1.5)) - ramp(t, g.hosesFrom, g.hosesTo));
        o.turn(HOSE_OX, 0, hose, 0);
        o.turn(HOSE_FUEL, 0, -hose, 0);
        double thrust = linear(t, ig, f), quake = t > ig && t < f ? (0.35 + thrust * 0.7) * (quick ? 0.6 : 1) : 0;
        double jx = quake * Math.sin(t * 71), jz = quake * Math.cos(t * 83);
        shipFlight(o, g, t, held);
        o.bones[SHIP.ordinal() * RocketPose.STRIDE] += (float) jx;
        o.bones[SHIP.ordinal() * RocketPose.STRIDE + RocketPose.Z] += (float) jz;
        double test = quick ? 0 : Math.sin(ramp(t, f - 5.6, f - 3.8) * Math.PI * 4) * 16;
        double glide = ramp(t, g.shipCaught - 18, g.shipCaught - 17) - ramp(t, g.shipCaught - 9, g.shipCaught - 7.5);
        double steady = 24 * (ramp(t, g.shipCaught - 18, g.shipCaught - 17) - ramp(t, g.shipCaught - 9, g.shipCaught - 7));
        o.turn(FLAP_L, -test + glide * 14 * Math.sin(t * 5 + 1.7) + steady, 0, 0);
        o.turn(FLAP_R, test + glide * 14 * Math.sin(t * 5) + steady, 0, 0);
        double free = 9 * (ramp(t, f - 0.12, f + 0.04) - ramp(t, g.downTo + 0.2, g.downTo + 0.9));
        o.move(HOLD0, free, 0, free);
        o.move(HOLD1, free, 0, -free);
        o.move(HOLD2, -free, 0, -free);
        o.move(HOLD3, -free, 0, free);
        for (int side = 1; side >= -1; side -= 2) {
            booster(o, g, side, t, side > 0 ? openR : openL, held, thrust, jx, jz);
        }
        double burn = g.shipCaught - SHIP_WARM;
        o.flames[RocketPose.SHIP] = (float) (t < ig ? 0 : t < f ? 0.3 + 0.5 * thrust + 0.2 * ramp(t, f - 0.3, f) : t - f < 10 ? 1
                : t > burn - 0.4 && t < g.shipCaught + 0.1 ? 0.85 - 0.3 * linear(t, burn, g.shipCaught - 2) : 0);
        o.singleEngine = t > g.shipCaught - 5;
        o.heat = (float) (t < ig ? 0 : t < f + 1.4 ? linear(t, ig, f) : Math.exp(-(t - f - 1.4) / 7));
        double n0 = quick ? 0.1 : 0.4;
        int down = t < n0 ? 10 : Math.max(0, (int) Math.ceil(10 * (1 - linear(t, n0, f))));
        o.tower = t < ig ? 10 : t < g.lampsBack ? 0 : (int) Math.min(10, Math.floor(10 * (t - g.lampsBack) / (g.end - 0.5 - g.lampsBack)));
        o.countdown = t < f + 0.5 ? down : o.tower;
        double fuel = ramp(t, g.fuelFrom, g.fuelTo), cold = t < ig + 0.15 ? 1 : 0;
        frost(o, level, Math.max(cold, linear(next, 0.02, 1) * fuel), 0.96 * Math.max(cold, g.boosters ? fuel : 1),
                (quick ? 0.6 : 0.4) + (quick ? 0.35 : 0.55) * ramp(t, f + 14, g.shipCaught - 4) - 0.55 * next * fuel);
        soot(o, g.boosters && t > g.boostersCaught && t < mix(g.fuelFrom, g.fuelTo, 0.5));
        boolean moving = t > f + 5 && t < f + 15 || t > g.hugFrom && t < g.hugTo + 2 || t > g.downFrom && t < g.downTo;
        o.vent = t < ig ? 1 : 0;
        o.flood = (float) (ramp(t, 0, 0.6) - ramp(t, g.end - 1, g.end));
        o.armLight = t > f + 5 && t < g.downTo ? 1 : 0;
        o.guide = (float) (ramp(t, g.shipCaught - (quick ? 16 : 26), g.shipCaught - (quick ? 15 : 24)) - ramp(t, g.shipCaught + 0.4, g.shipCaught + 1.4));
        o.work = moving ? 1 : t > g.fuelFrom && t < g.fuelTo ? 0.7F : 0.3F;
    }

    private static void booster(RocketPose o, Timing g, int side, double t, double open, double held, double thrust, double jx, double jz) {
        boolean left = side < 0;
        RocketBone bone = left ? BOOSTER_L : BOOSTER_R;
        if (!g.level.boosters()) {
            return;
        }
        double c = caught(g, side), f = g.liftoff;
        if (!g.boosters) {
            // An ordinary delivery leaves them on the pad.
            return;
        }
        double docked = g.hugTo + late(side) * 4;
        hands(o, side, 1 - holds(g, side, t, 0.3, 0, 2.4, 3.5), 1 - holds(g, side, t, 1, 0.4, 3.6, 5.2),
                ramp(t, g.separation - 0.45, g.separation) - ramp(t, docked + 0.3, docked + 1.4));
        if (t >= c) {
            double[] hold = onArm(side, open, held);
            o.move(bone, hold[0], hold[1], hold[2]);
        } else if (t >= f) {
            boosterFlight(o, bone, g, side, t);
        } else {
            o.move(bone, jx, 0, jz);
        }
        double deployed = ramp(t, g.separation + UPRIGHT[1], g.separation + UPRIGHT[1] + 1.8) - ramp(t, c + 4, c + 8);
        double fly = ramp(t, g.separation + UPRIGHT[1] + 2, g.separation + UPRIGHT[1] + 4) * (1 - ramp(t, c - 3, c - 0.6));
        for (int i = 0; i < 4; i++) {
            o.turn((left ? GRIDFIN_L0 : GRIDFIN_R0).then(i), 88 * deployed, 0, fly * 9 * Math.sin(t * 2.3 + i * 1.6 + side));
        }
        double v = t - g.separation, burn = c - WARM;
        o.flames[left ? RocketPose.LEFT : RocketPose.RIGHT] = (float) (t < g.ignition + 0.25 ? 0
                : v < 0 ? linear(t, g.ignition + 0.25, f) * 0.35 + 0.65 * ramp(t, f - 0.25, f)
                : v < 0.02 ? 0 : v > BOOST[0] && v < BOOST[1] ? push(v, BOOST) : t > burn && t < c + 0.1 ? 0.85 - 0.4 * linear(t, burn, c - 2) : 0);
    }

    /**
     * The whole show on one clock: the crane loads the hold during the {@link #LOADING} seconds before the lever, then
     * the flight, then rest. {@code shares} is what the stands hold of the goal under way; the crane only works on
     * full ones.
     */
    public static void pose(RocketPose o, Timing g, double t, float[] shares, double clock) {
        if (t >= g.end || t < -LOADING) {
            idle(o, g.level, shares, clock, 0);
        } else if (t >= 0) {
            launch(o, g, t, shares);
        } else {
            idle(o, g.level, FULL, clock, 1 + t / LOADING);
        }
        double spin = clock * 40 % 360;
        o.turn(WHEEL, 0, 0, spin);
        o.turn(PINION, 0, 0, -(clock * 40 * WHEEL_RATIO % 360));
        o.turn(PORTK_GEAR, 0, 0, clock * 40 * WHEEL_RATIO % 360);
    }
}
