package fr.thegostsniperfr.arffornia.client.launch;

import com.mojang.blaze3d.vertex.BufferBuilder;
import org.joml.Vector3d;

/**
 * Puts launch shapes on a sphere around the camera. A point keeps its direction and loses its distance, so a launch
 * far beyond the render distance looks right and never meets the far plane. Local axes: {@code u} to the right as seen
 * from the player, {@code h} up, {@code w} away from the player.
 */
final class SkyBrush {
    private final Vector3d scratch = new Vector3d();
    private final Vector3d other = new Vector3d();
    private BufferBuilder out;
    private double baseX;
    private double baseY;
    private double baseZ;
    private double rightX;
    private double rightZ;
    private double radius;
    final float[] haze = new float[3];
    float hazeAmount;

    void begin(BufferBuilder out) {
        this.out = out;
    }

    /** The launch's foot relative to the camera, and the sphere to draw on. */
    void place(double x, double y, double z, double radius) {
        baseX = x;
        baseY = y;
        baseZ = z;
        this.radius = radius;
        double length = Math.max(1.0E-3, Math.sqrt(x * x + z * z));
        rightX = -z / length;
        rightZ = x / length;
    }

    double distanceTo(double u, double h, double w) {
        return local(scratch, u, h, w).length();
    }

    private Vector3d local(Vector3d to, double u, double h, double w) {
        return to.set(baseX + rightX * u + rightZ * w, baseY + h, baseZ + rightZ * u - rightX * w);
    }

    /** How much a point sinks into the haze: whole on the horizon, none from about 14 degrees up. */
    private double hazeAt(Vector3d point) {
        double sine = point.y / Math.max(1.0E-3, point.length());
        double low = 1 - LaunchMotion.clamp(sine / 0.24);
        return LaunchMotion.clamp(hazeAmount + (1 - hazeAmount) * 0.75 * low * low);
    }

    private double horizonFade(Vector3d point) {
        double sine = point.y / Math.max(1.0E-3, point.length());
        return LaunchMotion.smooth(-0.05, 0.02, sine);
    }

    private void vertex(Vector3d p, float r, float g, float b, float a) {
        double haze = hazeAt(p);
        double alpha = a * horizonFade(p);
        double scale = radius / Math.max(1.0E-3, p.length());
        out.addVertex((float) (p.x * scale), (float) (p.y * scale), (float) (p.z * scale));
        out.setColor((float) (r + (this.haze[0] - r) * haze), (float) (g + (this.haze[1] - g) * haze),
                (float) (b + (this.haze[2] - b) * haze), (float) alpha);
    }

    void vertex(double u, double h, double w, float r, float g, float b, float a) {
        vertex(local(scratch, u, h, w), r, g, b, a);
    }

    /** One soft square facing the camera; needs the textured format. */
    void puff(double u, double h, double w, double half, int sprite, int sprites, boolean mirrored, float r, float g, float b, float a) {
        float u0 = (sprite + (mirrored ? 1 : 0)) / (float) sprites;
        float u1 = (sprite + (mirrored ? 0 : 1)) / (float) sprites;
        Vector3d centre = local(new Vector3d(), u, h, w);
        Vector3d right = new Vector3d(-centre.z, 0, centre.x);
        if (right.lengthSquared() < 1.0E-6) {
            right.set(1, 0, 0);
        }
        right.normalize(half);
        Vector3d up = new Vector3d(right).cross(centre).normalize(half);
        corner(centre, right, up, -1, -1, u0, 1, r, g, b, a);
        corner(centre, right, up, 1, -1, u1, 1, r, g, b, a);
        corner(centre, right, up, 1, 1, u1, 0, r, g, b, a);
        corner(centre, right, up, -1, 1, u0, 0, r, g, b, a);
    }

    private void corner(Vector3d centre, Vector3d right, Vector3d up, int sx, int sy, float tu, float tv, float r, float g, float b, float a) {
        other.set(centre).fma(sx, right).fma(sy, up);
        vertex(other, r, g, b, a);
        out.setUv(tu, tv);
    }

    /** A strip between two points that always shows its width to the camera. */
    void strip(double u0, double h0, double w0, double half0, float a0, double u1, double h1, double w1, double half1, float a1,
               float r0, float g0, float b0, float r1, float g1, float b1) {
        Vector3d from = local(new Vector3d(), u0, h0, w0);
        Vector3d to = local(new Vector3d(), u1, h1, w1);
        Vector3d side = new Vector3d(to).sub(from).cross(from);
        if (side.lengthSquared() < 1.0E-9) {
            return;
        }
        side.normalize();
        vertex(other.set(from).fma(half0, side), r0, g0, b0, a0);
        vertex(other.set(to).fma(half1, side), r1, g1, b1, a1);
        vertex(other.set(to).fma(-half1, side), r1, g1, b1, a1);
        vertex(other.set(from).fma(-half0, side), r0, g0, b0, a0);
    }

    /** True when a face with this outward normal, at this point, looks at the camera. */
    boolean facesCamera(double u, double h, double w, double nu, double nh, double nw) {
        Vector3d p = local(scratch, u, h, w);
        double nx = rightX * nu + rightZ * nw;
        double nz = rightZ * nu - rightX * nw;
        return p.x * nx + p.y * nh + p.z * nz < 0;
    }
}
