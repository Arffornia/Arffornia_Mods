package fr.thegostsniperfr.arffornia.rocket;

import static fr.thegostsniperfr.arffornia.rocket.RocketBone.*;

/**
 * Every pose of the rocket as a pure function of the seconds since the lever, so any client can join at any moment.
 * Ported from {@code c5_motion.mjs} (Arffornia_Assets, concepts/space-elevator-2) for its "middle" level, and compared
 * with it in {@code RocketMotionTest}. Lengths are model pixels, 16 per block; the pad is {@link #PAD} pixels up.
 */
public final class RocketMotion {
    public static final double PAD = 336, BX = 88, GRIP = PAD + 234, LIFT = 320;
    public static final double WARM = 11, SHIP_WARM = 10;
    /** The crane loads the hold for this long before the lever. */
    public static final double LOADING = 36;
    private static final double GZ = -142, HX = 38, HZ = -88, LINK = 70, B = 16, RAD = Math.PI / 180;
    private static final double[] DOCK = {Math.atan2(BX - HX, -HZ), Math.hypot(BX - HX, HZ)};
    private static final double[] WIDE = {84 * RAD, 138};
    private static final double[] NEAR = {Math.atan2(BX + 30 - HX, -HZ), Math.hypot(BX + 30 - HX, HZ)};
    private static final double CTOP = GRIP + 135, TOWER = 1040, BOOM_Y = 1112, HOLD_Y = PAD + 244, PARK_Z = 200, INSIDE = -24, TROLLEY_Z = GZ + 400;
    private static final double HOOK_REST = BOOM_Y - 116, ROPE_LENGTH = 100, SLING_LENGTH = 31, WHEEL_RATIO = 47.0 / 8;
    private static final double SHIP_FROST = 126.0 / 191, BOOSTER_FROST = 176.0 / 241;
    private static final double[][] STANDS = {{-208, 192}, {-80, 240}, {80, 240}, {208, 192}};
    private static final double[] REST = solve(DOCK[0], DOCK[1]);

    /** The three sizes of flight: an ordinary delivery, a hard goal, a stage opened. */
    public enum Grade {
        ORDINARY(3.2, 2.0), GOAL(6.5, 4.9), STAGE(10.5, 8.7);

        /** Ignition, lift-off, boosters away, boosters caught, ship caught, seated, end. */
        public final double ignition, liftoff, separation, boostersCaught, shipCaught, end;
        public final boolean boosters;
        final double lampsBack, hugFrom, hugTo, downFrom, downTo, hosesFrom, hosesTo, fuelFrom, fuelTo;

        Grade(double liftoff, double ignition) {
            this.liftoff = liftoff;
            this.ignition = ignition;
            separation = liftoff + 5;
            boosters = liftoff > 5;
            if (boosters) {
                lampsBack = boostersCaught = liftoff + 32;
                shipCaught = liftoff + 144;
                hugFrom = liftoff + 148;
                hugTo = liftoff + 174;
                downFrom = liftoff + 178;
                downTo = liftoff + 222;
                hosesFrom = liftoff + 226;
                hosesTo = fuelFrom = liftoff + 230;
                fuelTo = liftoff + 312;
                end = liftoff + 322;
            } else {
                lampsBack = liftoff + 4;
                boostersCaught = hugFrom = hugTo = Double.POSITIVE_INFINITY;
                shipCaught = 46;
                downFrom = 49;
                downTo = 62;
                hosesFrom = 63;
                hosesTo = fuelFrom = 65.5;
                fuelTo = 73;
                end = 76;
            }
        }

        public double seated() {
            return downTo;
        }

        public double refuel() {
            return fuelFrom;
        }

        public double lowering() {
            return downFrom;
        }

        public double[] refuelSpan() {
            return new double[] {fuelFrom, fuelTo};
        }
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

    private static double climb(Grade g, double u) {
        if (u <= 0) {
            return 0;
        }
        return (g.boosters ? 3 * u * u + 0.9 * u * u * u : 3.8 * u * u + 1.5 * u * u * u) * B;
    }

    private static double drift(double u) {
        return 0.35 * Math.pow(Math.max(0, u - 1.6), 2.6) * B;
    }

    private static double lean(Grade g, double u) {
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

    /** Where an arm holds a booster, relative to its docked place: x, y, z, then the turn around y. */
    static double[] onArm(int side, double open, double dy) {
        double[] q = hand(open);
        return new double[] {side * (HX + LINK * (Math.sin(q[0]) + Math.sin(q[1])) - BX), dy,
                HZ + LINK * (Math.cos(q[0]) + Math.cos(q[1])), side * (q[1] - REST[1]) / RAD};
    }

    private static double sag(double t, double caught, double px) {
        return t > caught ? -px * Math.exp(-(t - caught) * 1.5) * Math.sin((t - caught) * 7) : 0;
    }

    private static double late(int side) {
        return side > 0 ? 0 : 0.45;
    }

    private static double carriageHeight(Grade g, double t) {
        double y = LIFT * (ramp(t, g.liftoff + 5.5, g.liftoff + 15) - ramp(t, g.downFrom, g.downTo)) + sag(t, g.shipCaught, 7);
        return g.boosters ? y + sag(t, g.boostersCaught, 5) + sag(t, g.boostersCaught + 0.45, 5) : y;
    }

    private static double armOpen(Grade g, double t, int side) {
        double from = g.boosters ? g.hugFrom + late(side) * 4 : g.downTo + 0.2;
        double to = g.boosters ? g.hugTo + late(side) * 4 : g.downTo + 3;
        return ramp(t, g.liftoff - 3, g.liftoff - 0.8) - ramp(t, from, to);
    }

    private static double caught(Grade g, int side) {
        return g.boosters ? g.boostersCaught + late(side) : g.downTo + 4;
    }

    private static double brake(double t, double caught, double warm, double low) {
        return low * B * Math.pow(1 - linear(t, caught - warm, caught), 2.25);
    }

    private static void boosterFlight(RocketPose o, RocketBone bone, Grade g, int side, double t) {
        double c = g.boostersCaught + late(side), u = t - g.liftoff, us = g.separation - g.liftoff, v = t - g.separation;
        if (v < 0) {
            o.move(bone, 0, climb(g, u), drift(u));
            o.turn(bone, lean(g, u), 0, 0);
            return;
        }
        double[] hold = onArm(side, 1, LIFT);
        double y0 = climb(g, us), vy = (climb(g, us + 0.05) - y0) / 0.05, z0 = drift(us), low = 170, burn = c - WARM, apex = 5;
        double fall = burn - g.separation - apex, speed = 2.25 * low * B / WARM, top = LIFT + low * B + speed * fall / 2;
        double y;
        if (v < apex) {
            y = y0 + (top - y0) * (1 - Math.pow(1 - v / apex, Math.max(1.6, vy * apex / (top - y0))));
        } else if (t < burn) {
            double q = (v - apex) / fall;
            y = top - speed * fall / 2 * q * q;
        } else {
            y = LIFT + brake(t, c, WARM, low);
        }
        double out = side * 30 * B * ramp(v, 0, 5), home = ramp(t, burn - 5, c - 3.5);
        double weave = Math.sin(linear(t, burn, c - 3) * Math.PI) * 20;
        double tip = -side * 104 * (ramp(v, 0.5, 2.8) - ramp(v, 4, 6.5)) + side * 9 * (ramp(v, 6.5, 8) - ramp(t, burn + 1, c - 5));
        double sway = 2.2 * Math.sin(t * 1.7 + side) * (ramp(v, 6, 7) - ramp(t, c - 6, c - 3));
        o.move(bone, mix(out, hold[0], home) + side * weave, y, mix(z0 * (1 + 0.6 * ramp(v, 0, 5)), hold[2], home));
        o.turn(bone, lean(g, us) * (1 - ramp(v, 0.3, 2)) + sway, mix(0, hold[3], ramp(v, 5, 11)), tip + sway * 0.6);
    }

    private static void shipFlight(RocketPose o, Grade g, double t, double held) {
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
            double y = LIFT + (t < burn ? low * B + (burn - t) * speed : brake(t, g.shipCaught, SHIP_WARM, low));
            double belly = -76 * (1 - ramp(t, burn - 0.6, burn + 1.9)) + 6 * (ramp(t, burn + 1.2, burn + 2.3) - ramp(t, burn + 2.6, burn + 4.6));
            o.move(SHIP, 9 * Math.sin((t - burn) * 1.1) * (1 - ramp(t, burn + 1, g.shipCaught - 4.5)), y, 46 * B * (1 - ramp(t, burn - fall, burn + 5)));
            o.turn(SHIP, belly, 0, 0);
        }
    }

    // ------------------------------------------------------------------ tower and quay

    private static void crane(RocketPose o, double up, double hookY, double z, double slew, double swing) {
        double d = hookY - HOOK_REST;
        o.turn(SLEW, 0, slew, 0);
        o.turn(BOOM, -82 * up, 0, 0);
        o.move(TROLLEY, 0, 0, z - TROLLEY_Z);
        o.turn(HANG, 82 * up, 0, 0);
        o.move(HOOK, 0, d, 0);
        o.turn(HOOK, swing, -slew, 0);
        o.turn(ROPE, swing * 0.2, 0, 0);
        o.height(ROPE, Math.max(0.05, (ROPE_LENGTH - d) / ROPE_LENGTH));
    }

    /** Each unit delivered is an equal share of the goal: it slides out through its curtain onto the pallet of its kind. */
    private static void stands(RocketPose o, double share) {
        double n = clamp(share) * 12;
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 3; j++) {
                double d = n - (j * 4 + i), u = d >= 0.999 ? 1 : ramp(d, 0.05, 0.75);
                o.move(UNIT0_0.then(i * 3 + j), 0, 0, INSIDE * (1 - u));
                o.show(UNIT0_0.then(i * 3 + j), d > 0.02);
                o.turn(CUR0_0.then(i * 3 + j), -84 * (d >= 1 ? 0 : ramp(d, 0, 0.1) - ramp(d, 0.62, 0.8)), 0, 0);
            }
        }
    }

    private static void tower(RocketPose o, double dy, double openLeft, double openRight) {
        double length = TOWER + 12 - CTOP;
        o.move(CARRIAGE, 0, dy, 0);
        for (int side = -1; side <= 1; side += 2) {
            boolean left = side < 0;
            double[] q = hand(left ? openLeft : openRight);
            o.height(left ? CABLE_L : CABLE_R, (length - dy) / length);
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

    private static void frost(RocketPose o, double ship, double booster, double tank) {
        o.height(FROST_SHIP, ship * SHIP_FROST);
        o.height(FROST_L, booster * BOOSTER_FROST);
        o.height(FROST_R, booster * BOOSTER_FROST);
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

    /** At rest: {@code fill} is the share of the goal delivered, {@code load} the crane's work once it is all there. */
    static void idle(RocketPose o, double fill, double time, double load) {
        o.reset();
        double f = clamp(fill), k = clamp(load), n = k * 4;
        int i = Math.min(3, (int) Math.floor(n + 1e-6));
        boolean done = k >= 0.9999, busy = k > 0.0005 && !done;
        double u = busy ? n - i : 0;
        tower(o, 0, 0, 0);
        cradle(o, 0);
        stands(o, f);
        for (int s = 0; s < 4; s++) {
            o.show(PAL0.then(s), s >= (done ? 4 : busy ? i + (u >= 0.86 ? 1 : 0) : 0));
        }
        if (busy) {
            double at = 74, low = 6 + SLING_LENGTH, high = HOOK_REST + 46, row = HOLD_Y + i * 24 + 26;
            double sx = STANDS[i][0], sz = STANDS[i][1], angle = Math.atan2(sx, sz - GZ) / RAD, reach = GZ + Math.hypot(sx, sz - GZ);
            double y = u < 0.3 ? mix(high, low, ramp(u, 0.08, 0.29)) : u < 0.9 ? mix(low, row, ramp(u, 0.33, 0.62)) : mix(row, high, ramp(u, 0.95, 1));
            double z = u < 0.3 ? mix(i > 0 ? at : PARK_Z, reach, ramp(u, 0, 0.1)) : mix(reach, at, ramp(u, 0.64, 0.82));
            double slew = angle * (ramp(u, 0, 0.1) - ramp(u, 0.46, 0.63));
            crane(o, 0, y, z, slew, 0);
            boolean grab = u >= 0.31 && u < 0.86;
            o.show(SLING, grab);
            if (grab) {
                double q = slew * RAD, d = z - GZ;
                o.move(PAL0.then(i), d * Math.sin(q) - sx, y - low, GZ + d * Math.cos(q) - sz);
            }
        } else {
            crane(o, 0, HOOK_REST + 46, done ? 74 : PARK_Z, 0, Math.sin(time * 0.9) * 0.5);
            o.show(SLING, false);
        }
        for (int c = 0; c < 12; c++) {
            int r = c / 3;
            boolean here = done || r < i || r == i && u >= 0.86;
            o.move(LOAD0.then(c), 0, 0, here && r == i && !done ? 56.5 * (1 - ramp(u, 0.86, 0.94)) : 0);
            o.show(LOAD0.then(c), here);
        }
        double open = 1 - ramp(k, 0.99, 0.9999);
        o.turn(DOOR_R, 0, 112 * open, 0);
        o.turn(DOOR_L, 0, -112 * open, 0);
        o.turn(LEVER, -28, 0, 0);
        soot(o, false);
        frost(o, linear(f, 0.02, 1), 0.96, 0.95 - 0.55 * f);
        o.ready = done;
        o.vent = (float) (0.25 + 0.75 * f);
        o.work = busy ? 1 : 0.35F;
    }

    static void launch(RocketPose o, Grade g, double t, double next) {
        o.reset();
        double f = g.liftoff, ig = g.ignition, held = carriageHeight(g, t), openL = armOpen(g, t, -1), openR = armOpen(g, t, 1);
        boolean quick = !g.boosters;
        tower(o, held, openL, openR);
        cradle(o, ramp(t, f - 2, f - 0.7) - ramp(t, f + 8.6, f + 10.4) + ramp(t, g.shipCaught - 9, g.shipCaught - 7) - ramp(t, g.shipCaught - 1.1, g.shipCaught));
        double up = ramp(t, quick ? 0.25 : f - 6, quick ? 1.95 : f - 3.2) - ramp(t, g.downTo + 3, g.downTo + 7);
        double turned = ramp(t, f + 6, f + 12) - ramp(t, g.downTo - 6, g.downTo + 1);
        crane(o, up, HOOK_REST + 46, mix(74, PARK_Z, ramp(t, g.shipCaught, g.shipCaught + 2)), 0, 0);
        o.turn(SLEW, 0, -180 * turned, 0);
        o.show(SLING, false);
        stands(o, next);
        for (int c = 0; c < 12; c++) {
            o.show(LOAD0.then(c), t < f + 20);
        }
        double open = ramp(t, g.end - 1.3, g.end - 0.1);
        o.turn(DOOR_R, 0, 112 * open, 0);
        o.turn(DOOR_L, 0, -112 * open, 0);
        double h0 = ig - (quick ? 1.2 : 2.6), hose = 70 * (ramp(t, h0, h0 + (quick ? 0.9 : 1.5)) - ramp(t, g.hosesFrom, g.hosesTo));
        o.turn(HOSE_OX, 0, hose, 0);
        o.turn(HOSE_FUEL, 0, -hose, 0);
        o.turn(LEVER, mix(-28, 34, ramp(t, 0, 0.25)) - 62 * ramp(t, g.end - 1, g.end - 0.3), 0, 0);
        double thrust = linear(t, ig, f), quake = t > ig && t < f ? (0.35 + thrust * 0.7) * (quick ? 0.6 : 1) : 0;
        double jx = quake * Math.sin(t * 71), jz = quake * Math.cos(t * 83);
        shipFlight(o, g, t, held);
        o.bones[SHIP.ordinal() * RocketPose.STRIDE] += (float) jx;
        o.bones[SHIP.ordinal() * RocketPose.STRIDE + RocketPose.Z] += (float) jz;
        double test = quick ? 0 : Math.sin(linear(t, f - 5.4, f - 4) * Math.PI * 4) * 16;
        double glide = t > g.shipCaught - 18 && t < g.shipCaught - 8 ? 1 : 0;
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
        frost(o, Math.max(cold, linear(next, 0.02, 1) * fuel), 0.96 * Math.max(cold, quick ? 1 : fuel),
                (quick ? 0.6 : 0.4) + (quick ? 0.35 : 0.55) * ramp(t, f + 14, g.shipCaught - 4) - 0.55 * next * fuel);
        soot(o, g.boosters && t > g.boostersCaught && t < mix(g.fuelFrom, g.fuelTo, 0.5));
        boolean moving = t > f + 5 && t < f + 15 || t > g.hugFrom && t < g.hugTo + 2 || t > g.downFrom && t < g.downTo;
        o.vent = t < ig ? 1 : 0;
        o.flood = (float) (ramp(t, 0, 0.6) - ramp(t, g.end - 1, g.end));
        o.armLight = t > f + 5 && t < g.downTo ? 1 : 0;
        o.guide = (float) (ramp(t, g.shipCaught - (quick ? 16 : 26), g.shipCaught - (quick ? 15 : 24)) - ramp(t, g.shipCaught + 0.4, g.shipCaught + 1.4));
        o.work = moving ? 1 : t > g.fuelFrom && t < g.fuelTo ? 0.7F : 0.3F;
    }

    private static void booster(RocketPose o, Grade g, int side, double t, double open, double held, double thrust, double jx, double jz) {
        boolean left = side < 0;
        RocketBone bone = left ? BOOSTER_L : BOOSTER_R;
        double c = caught(g, side), f = g.liftoff;
        double claw = 46 * (ramp(t, f - 4.4, f - 3.8) - ramp(t, c - 0.3, c));
        o.turn(left ? CLAW_LA : CLAW_RA, 0, claw, 0);
        o.turn(left ? CLAW_LB : CLAW_RB, 0, -claw, 0);
        o.move(left ? HEAD_L : HEAD_R, 0, 0, -18 * (ramp(t, f - 3.8, f - 3) - ramp(t, c - 1, c - 0.4)));
        if (!g.boosters) {
            // An ordinary delivery leaves them on the tower.
            return;
        }
        if (t >= c) {
            double[] hold = onArm(side, open, held);
            o.move(bone, hold[0], hold[1], hold[2]);
            o.turn(bone, 0, hold[3], 0);
        } else if (t >= f) {
            boosterFlight(o, bone, g, side, t);
        } else {
            o.move(bone, jx, 0, jz);
        }
        double deployed = ramp(t, g.separation + 1.2, g.separation + 2.4) - ramp(t, c + 4, c + 8);
        double fly = ramp(t, g.separation + 5, g.separation + 6) * (1 - linear(t, c - 2, c - 0.6));
        for (int i = 0; i < 4; i++) {
            o.turn((left ? GRIDFIN_L0 : GRIDFIN_R0).then(i), 88 * deployed, 0, fly * 16 * Math.sin(t * 3.7 + i * 1.6 + side));
        }
        double v = t - g.separation, burn = c - WARM;
        o.flames[left ? RocketPose.LEFT : RocketPose.RIGHT] = (float) (t < g.ignition + 0.25 ? 0
                : v < 0 ? linear(t, g.ignition + 0.25, f) * 0.35 + 0.65 * ramp(t, f - 0.25, f)
                : v < 0.02 ? 0 : v > 2 && v < 4 ? 0.5 : t > burn && t < c + 0.1 ? 0.85 - 0.4 * linear(t, burn, c - 2) : 0);
    }

    /**
     * The whole show on one clock: the crane loads the hold during the {@link #LOADING} seconds before the lever, then
     * the flight, then rest. {@code fill} is the share of the next goal already delivered.
     */
    public static void pose(RocketPose o, Grade grade, double t, double fill, double clock) {
        if (t >= grade.end) {
            idle(o, fill, clock, 0);
        } else if (t >= 0) {
            launch(o, grade, t, fill);
        } else {
            idle(o, t < -LOADING ? fill : 1, clock, 1 + t / LOADING);
        }
        double spin = clock * 40 % 360;
        o.turn(WHEEL, 0, 0, spin);
        o.turn(PINION, 0, 0, -(clock * 40 * WHEEL_RATIO % 360));
        o.turn(PORTK_GEAR, 0, 0, clock * 40 * WHEEL_RATIO % 360);
    }
}
