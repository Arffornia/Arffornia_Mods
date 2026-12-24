package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.GRIP;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.PAD;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.SHIP_WARM;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.mix;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.ramp;

import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Timing;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;

/**
 * The guided view as a pure function of the moment, so joining late finds the right shot. Ported from
 * {@code c5_page/film.js}. Blocks from the foot of the tower.
 */
final class RocketFilm {
    /** Seconds after the separation spent beside the ship, and how high the grid fins sit on a booster at rest. */
    private static final double SHIP_CLIMBS = 4.5, FINS = 588 / 16.0;
    private static final double FOOT = 21;

    /** Heights of the picked level: middle of the rocket, ring that catches the ship, jaws that catch the boosters. */
    private double middle, ring, gripped;
    double x, y, z, lookX, lookY, lookZ, fov;
    /** Shots being blended: x y z, look x y z, field of view. Kept so that no frame allocates. */
    private final double[] from = new double[7], to = new double[7], close = new double[7];

    private void set(double x, double y, double z, double lookX, double lookY, double lookZ, double fov) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.lookX = lookX;
        this.lookY = lookY;
        this.lookZ = lookZ;
        this.fov = fov;
    }

    private void orbit(double angle, double radius, double y, double lookY, double fov) {
        set(Math.sin(angle) * radius, y, Math.cos(angle) * radius, 0, lookY, 0, fov);
    }

    void at(Timing g, double t, RocketPose pose, double clock) {
        double top = g.level.top(), lift = g.level.lift();
        middle = (FOOT + (PAD + g.level.tip()) / 16) / 2;
        ring = (PAD + 345 + top + lift) / 16;
        gripped = (GRIP + Math.max(0, top) + lift) / 16;
        double sx = pose.get(RocketBone.SHIP, RocketPose.X) / 16, sy = pose.get(RocketBone.SHIP, RocketPose.Y) / 16, sz = pose.get(RocketBone.SHIP, RocketPose.Z) / 16;
        double sway = Math.sin(clock * 0.35) * 0.6, ig = g.ignition, f = g.liftoff, ts = g.separation, c = g.boostersCaught, s = g.shipCaught;
        if (t < ig - (g.grade != RocketMotion.Grade.ORDINARY ? 2 : 0.9)) {
            set(-30 + Math.max(t, 0) * 0.9, 9 + Math.max(t, 0) * 0.35, 54 - Math.max(t, 0) * 0.6, 0, middle - 4 + Math.max(t, 0) * 0.3, 0, 60);
        } else if (t < ig + (g.grade != RocketMotion.Grade.ORDINARY ? 0.35 : 0.2)) {
            set(24, 23.5, 13 + sway, 0, 21.5, -1, 52);
        } else if (t < f + 1.7) {
            set(15 + sway, 1.62, 36 + (t - ig) * 0.8, 0, 23 + sy * 0.6, 0, 74);
        } else if (t < ts - 0.5 || !g.boosters && t < f + 7) {
            set(-58, 6 + (t - f), 88, sx * 0.5, 30 + sy * 0.93, sz * 0.7, 50);
        } else if (g.boosters && t < c + 11) {
            boosters(g, t, sway, sy, pose);
        } else if (t < f + 17) {
            double at = 34 + 20 * ramp(t, f + 6, f + 15);
            orbit(-0.55 + (t - f) * 0.012, 46, at + 3, at + 2, 56);
        } else if (!g.boosters && t < s - 18) {
            orbit(mix(-0.9, 0.7, (t - f - 17) / Math.max(1, s - f - 35)), 60, 15, 24, 56);
        } else if (g.boosters && t < s - 18) {
            double w = (t - c - 11) / (s - c - 29);
            if (w < 0.5) {
                orbit(mix(-0.8, 0.1, w * 2), 74, 14 + w * 12, 36, 58);
            } else {
                set(mix(-30, 30, w * 2 - 1), 7, 44, mix(-9, 9, w * 2 - 1), 6.5, 9, 58);
            }
        } else if (t < s - SHIP_WARM + 2.4) {
            set(34, sy + 34, sz + 40, 0, sy + 35, sz, 60);
        } else if (g.boosters && t < g.seated() + 2.5) {
            docking(g, t, sway, sy);
        } else if (t < s + 3) {
            double k = ramp(t, s - 4.5, s - 0.6);
            set(mix(34, 25, k), mix(sy + 56, ring + 7, k), mix(46, 17, k) - Math.max(0, t - s) * 0.5, 0, mix(sy + 34, ring - 1, k), -2, mix(64, 58, k));
        } else if (t < g.seated() - 5) {
            double angle = -0.6 + (t - s) * 0.012;
            set(Math.sin(angle) * 62, 13, Math.cos(angle) * 62, 0, 38 + sy * 0.6, 0, 60);
        } else if (t < g.seated() + 2.5) {
            set(21, 25.5, 18 + sway, 2, 22 + sy * 0.7, 0, 54);
        } else if (g.grade != RocketMotion.Grade.ORDINARY && t < g.refuelled()) {
            double w = (t - g.refuel()) / (g.refuelled() - g.refuel());
            orbit(mix(-0.75, 0.15, w), 62, 24, middle - 6, 54);
        } else {
            orbit(0.45 + (t - g.end) * 0.02, 82, 30, middle - 2, 50);
        }
    }

    private static void shot(double[] to, double x, double y, double z, double lookX, double lookY, double lookZ, double fov) {
        to[0] = x;
        to[1] = y;
        to[2] = z;
        to[3] = lookX;
        to[4] = lookY;
        to[5] = lookZ;
        to[6] = fov;
    }

    /** Moves the first shot towards the second. */
    private static void blend(double[] shot, double[] towards, double u) {
        for (int i = 0; i < shot.length; i++) {
            shot[i] = mix(shot[i], towards[i], u);
        }
    }

    private void set(double[] shot) {
        set(shot[0], shot[1], shot[2], shot[3], shot[4], shot[5], shot[6]);
    }

    /**
     * From the separation to the hands of the tower. The boosters turn round out of sight: the view climbs with the
     * ship, waits at the tower, then finds the right booster upright, its grid fins opening.
     */
    private void boosters(Timing g, double t, double sway, double shipY, RocketPose pose) {
        double rx = pose.get(RocketBone.BOOSTER_R, RocketPose.X) / 16, ry = pose.get(RocketBone.BOOSTER_R, RocketPose.Y) / 16, rz = pose.get(RocketBone.BOOSTER_R, RocketPose.Z) / 16;
        double c = g.boostersCaught, v = t - g.separation;
        if (t >= c + 4) {
            double k = ramp(t, c + 4, c + 9), a = 0.62 * k, away = mix(48, 34, k);
            set(Math.sin(a) * away + sway * 2 * (1 - k), gripped + mix(2, 4, k), Math.cos(a) * away, 5 * k, gripped - mix(5, 3, k), -4, mix(62, 54, k));
            return;
        }
        double upright = RocketMotion.UPRIGHT[1];
        if (v < SHIP_CLIMBS) {
            double sx = pose.get(RocketBone.SHIP, RocketPose.X) / 16, sz = pose.get(RocketBone.SHIP, RocketPose.Z) / 16;
            set(sx + 26, shipY + 56, sz + 34, sx, shipY + 50, sz, 50);
            return;
        }
        if (v < upright - 0.3) {
            orbit(-0.5 + v * 0.012, 58, gripped - 14, gripped - 3, 58);
            return;
        }
        RocketMotion.Flight f = g.flight(1);
        double cx = rx + RocketMotion.BX / 16, heart = ry + (PAD + f.heart) / 16, fins = ry + FINS + Math.max(0, g.level.top()) / 16, stay = ramp(t, c - 4, c);
        double aside = (rx + RocketMotion.BX / 16) * 0.8 * (1 - ramp(t, c - 10, c - 4));
        shot(from, cx + 9, fins + 4, rz + 15, cx, fins - 1.5, rz, 52);
        shot(to, mix(16, sway * 2, stay) + aside, mix(heart + 2, gripped + 2, stay), 48, aside, mix(heart - 1, gripped - 5, stay), -4, 62);
        blend(from, to, ramp(v, upright + 2.2, upright + 6));
        set(from);
    }

    /** No cut until the rocket stands on its pad: the ship comes down, the arms bring the boosters in, the clamps close, the hands let go, all goes down. */
    private void docking(Timing g, double t, double sway, double shipY) {
        double s = g.shipCaught, tied = g.hugTo + 1.8, up = g.level.lift() / 16.0, drop = Math.min(0, shipY - up), nose = 2 * middle - FOOT;
        shot(from, 34, shipY + 56, 46, 0, shipY + 34, -2, 64);
        shot(to, sway * 2, ring - 3, 50 * Math.max(1, (nose - FOOT) / 45), 0, middle + up, 0, 58);
        blend(from, to, ramp(t, s - 5, s + 1));
        shot(close, 5 + sway, gripped + 6 + drop, 25, 0.4, gripped - 1.6 + drop, 0, 40);
        shot(to, 17 + sway, gripped + 8 + drop, 17.5, 4.4, gripped - 0.2 + drop, 0, 38);
        blend(close, to, ramp(t, tied + 1.4, tied + 3));
        blend(from, close, ramp(t, g.hugFrom + 3, tied - 1));
        shot(to, -30, FOOT - 5, 60, 0, FOOT + 11 + shipY * 0.8, 0, 58);
        blend(from, to, ramp(t, g.lowering(), g.lowering() + 14));
        shot(to, 21, FOOT + 4.5, 18 + sway, 2, FOOT + 1 + shipY * 0.7, 0, 54);
        blend(from, to, ramp(t, g.seated() - 14, g.seated() - 1));
        set(from);
    }
}
