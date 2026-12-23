package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.GRIP;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.PAD;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.SHIP_WARM;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.WARM;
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
    private static final double FOOT = 21;

    /** Heights of the picked level: middle of the rocket, ring that catches the ship, jaws that catch the boosters. */
    private double middle, ring, gripped;
    double x, y, z, lookX, lookY, lookZ, fov;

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
        middle = (FOOT + (PAD + 508 + top) / 16) / 2;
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
        } else if (g.boosters && t < ts + 5) {
            double by = pose.get(RocketBone.BOOSTER_R, RocketPose.Y) / 16 + 30, k = ramp(t, ts + 1.3, ts + 2.8), gap = Math.abs(sy + 45 - by);
            double at = mix(by + Math.min(gap, 130) / 2, by, k), away = mix(Math.min(150, gap * 0.95 + 58), 88, k);
            set(-away * 0.66, at - 16, away * 0.75, 0, at, -6, 62);
        } else if (t < f + 17) {
            double at = 34 + 20 * ramp(t, f + 6, f + 15);
            orbit(-0.55 + (t - f) * 0.012, 46, at + 3, at + 2, 56);
        } else if (!g.boosters && t < s - 18) {
            orbit(mix(-0.9, 0.7, (t - f - 17) / Math.max(1, s - f - 35)), 60, 15, 24, 56);
        } else if (g.boosters && t < c + 11) {
            boosters(t, c, sway, pose);
        } else if (g.boosters && t < s - 18) {
            double w = (t - c - 11) / (s - c - 29);
            if (w < 0.5) {
                orbit(mix(-0.8, 0.1, w * 2), 74, 14 + w * 12, 36, 58);
            } else {
                set(mix(-30, 30, w * 2 - 1), 7, 44, mix(-9, 9, w * 2 - 1), 6.5, 9, 58);
            }
        } else if (t < s - SHIP_WARM + 2.4) {
            set(34, sy + 34, sz + 40, 0, sy + 35, sz, 60);
        } else if (t < s + 3) {
            double k = ramp(t, s - 4.5, s - 0.6);
            set(mix(34, 25, k), mix(sy + 56, ring + 7, k), mix(46, 17, k) - Math.max(0, t - s) * 0.5, 0, mix(sy + 34, ring - 1, k), -2, mix(64, 58, k));
        } else if (g.boosters && t < g.lowering() - 1) {
            set(sway * 3, ring - 1, 47, 0, ring - 9, 0, 58);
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

    private void boosters(double t, double c, double sway, RocketPose pose) {
        double rx = pose.get(RocketBone.BOOSTER_R, RocketPose.X) / 16, ry = pose.get(RocketBone.BOOSTER_R, RocketPose.Y) / 16, rz = pose.get(RocketBone.BOOSTER_R, RocketPose.Z) / 16;
        if (t < c - WARM + 2) {
            set(rx + 24, ry + 47, rz + 30, rx - 4, ry + 30, rz, 62);
        } else if (t < c - 3.6) {
            set(13, ry + 33, 48, 0, ry + 29, -4, 64);
        } else if (t < c + 4) {
            double k = ramp(t, c - 3.6, c);
            set(mix(13, sway * 2, k), mix(ry + 33, gripped + 2, k), mix(48, 46, k) - Math.max(0, t - c) * 0.5, 0, mix(ry + 29, gripped - 5, k), -4, mix(64, 62, k));
        } else {
            double a = 0.62 - (t - c - 4) * 0.02;
            set(Math.sin(a) * 34, gripped + 4, Math.cos(a) * 34, 5, gripped - 3, -3, 54);
        }
    }
}
