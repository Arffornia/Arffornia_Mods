package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A centripetal Catmull-Rom spline through the {@code camera_path} points, sampled by arc length so the speed never
 * jumps at a point, with an ease-in-out speed profile over the whole path. The view looks at a fixed target, or ahead
 * along the path when there is none, so the rotation is as smooth as the position.
 */
final class CameraPath {
    private static final int SAMPLES_PER_SEGMENT = 64;
    private static final double LOOK_AHEAD = 0.18;

    private final Vec3[] samples;
    private final double[] lengths;
    private final Vec3 lookAt;

    CameraPath(List<Vec3> points, Vec3 lookAt) {
        if (points.size() < 2) {
            throw new IllegalArgumentException("a camera path needs at least two points");
        }
        int segments = points.size() - 1;
        samples = new Vec3[segments * SAMPLES_PER_SEGMENT + 1];
        lengths = new double[samples.length];
        int n = 0;
        for (int i = 0; i < segments; i++) {
            Vec3 p0 = points.get(Math.max(0, i - 1));
            Vec3 p1 = points.get(i);
            Vec3 p2 = points.get(i + 1);
            Vec3 p3 = points.get(Math.min(points.size() - 1, i + 2));
            if (i == 0) {
                p0 = p1.add(p1.subtract(p2));
            }
            if (i == segments - 1) {
                p3 = p2.add(p2.subtract(p1));
            }
            for (int s = i == 0 ? 0 : 1; s <= SAMPLES_PER_SEGMENT; s++) {
                samples[n++] = centripetal(p0, p1, p2, p3, s / (double) SAMPLES_PER_SEGMENT);
            }
        }
        for (int i = 1; i < samples.length; i++) {
            lengths[i] = lengths[i - 1] + samples[i].distanceTo(samples[i - 1]);
        }
        this.lookAt = lookAt;
    }

    /** Ease-in-out (smootherstep): zero speed and zero acceleration at both ends. */
    static double ease(double t) {
        double c = Math.max(0, Math.min(1, t));
        return c * c * c * (c * (c * 6 - 15) + 10);
    }

    double length() {
        return lengths[lengths.length - 1];
    }

    /** Position at fraction {@code u} of the arc length, {@code u} in [0, 1]. */
    Vec3 at(double u) {
        double target = Math.max(0, Math.min(1, u)) * length();
        int lo = 0;
        int hi = lengths.length - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (lengths[mid] < target) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        double span = lengths[hi] - lengths[lo];
        double k = span <= 1e-9 ? 0 : (target - lengths[lo]) / span;
        return samples[lo].lerp(samples[hi], k);
    }

    /** The point the camera looks at when at fraction {@code u}. */
    Vec3 focus(double u) {
        if (lookAt != null) {
            return lookAt;
        }
        Vec3 here = at(u);
        double reach = u + LOOK_AHEAD;
        Vec3 ahead;
        if (reach <= 1) {
            ahead = at(reach);
        } else {
            Vec3 end = samples[samples.length - 1];
            Vec3 tangent = end.subtract(samples[samples.length - 2]).normalize();
            ahead = at(1).add(tangent.scale((reach - 1) * length()));
        }
        Vec3 dir = ahead.subtract(here);
        return here.add(dir.normalize().scale(8));
    }

    /** Minecraft yaw and pitch, in degrees, to look from {@code from} towards {@code to}. */
    static float[] rotation(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, horizontal));
        return new float[]{yaw, pitch};
    }

    private static Vec3 centripetal(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t0 = 0;
        double t1 = t0 + knot(p0, p1);
        double t2 = t1 + knot(p1, p2);
        double t3 = t2 + knot(p2, p3);
        double tt = t1 + (t2 - t1) * t;
        Vec3 a1 = blend(p0, p1, t0, t1, tt);
        Vec3 a2 = blend(p1, p2, t1, t2, tt);
        Vec3 a3 = blend(p2, p3, t2, t3, tt);
        Vec3 b1 = blend(a1, a2, t0, t2, tt);
        Vec3 b2 = blend(a2, a3, t1, t3, tt);
        return blend(b1, b2, t1, t2, tt);
    }

    private static double knot(Vec3 a, Vec3 b) {
        return Math.max(1e-4, Math.sqrt(a.distanceTo(b)));
    }

    private static Vec3 blend(Vec3 a, Vec3 b, double ta, double tb, double t) {
        double span = tb - ta;
        if (span <= 1e-9) {
            return a;
        }
        return a.scale((tb - t) / span).add(b.scale((t - ta) / span));
    }
}
