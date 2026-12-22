package fr.thegostsniperfr.arffornia.client.launch;

/** Solid shapes without a depth buffer: each is convex, and only the faces turned to the camera are drawn. */
final class SkyShapes {
    private static final int SIDES = 12;
    private static final double[] COS = new double[SIDES + 1];
    private static final double[] SIN = new double[SIDES + 1];

    static {
        for (int i = 0; i <= SIDES; i++) {
            COS[i] = Math.cos(Math.PI * 2 * i / SIDES);
            SIN[i] = Math.sin(Math.PI * 2 * i / SIDES);
        }
    }

    private SkyShapes() {
    }

    /** One band of a round hull: from height and radius {@code h0, r0} to {@code h1, r1} above the foot at {@code u, h}. */
    record Band(double h0, double r0, double h1, double r1, int colour) {
    }

    /** A round hull that leans by {@code tilt} (sideways blocks per block of height). */
    static void hull(SkyBrush brush, SkyLight light, Band[] bands, double u, double h, double tilt, double scale, float alpha) {
        for (Band band : bands) {
            double slope = (band.r0() - band.r1()) / Math.max(0.01, band.h1() - band.h0());
            for (int i = 0; i < SIDES; i++) {
                double nu = (COS[i] + COS[i + 1]) / 2;
                double nw = (SIN[i] + SIN[i + 1]) / 2;
                double y0 = band.h0() * scale;
                double y1 = band.h1() * scale;
                double r0 = band.r0() * scale;
                double r1 = band.r1() * scale;
                if (!brush.facesCamera(u + y0 * tilt + nu * r0, h + y0, nw * r0, nu, slope, nw)) {
                    continue;
                }
                float shade = shade(nu, slope, nw);
                quad(brush, light, band.colour(), shade, alpha,
                        u + y0 * tilt + COS[i] * r0, h + y0, SIN[i] * r0, u + y0 * tilt + COS[i + 1] * r0, h + y0, SIN[i + 1] * r0,
                        u + y1 * tilt + COS[i + 1] * r1, h + y1, SIN[i + 1] * r1, u + y1 * tilt + COS[i] * r1, h + y1, SIN[i] * r1);
            }
        }
        Band foot = bands[0];
        if (brush.facesCamera(u, h, 0, 0, -1, 0)) {
            for (int i = 0; i < SIDES; i += 2) {
                double r = foot.r0() * scale;
                quad(brush, light, foot.colour(), 0.45F, alpha, u, h, 0, u + COS[i] * r, h, SIN[i] * r,
                        u + COS[i + 1] * r, h, SIN[i + 1] * r, u + COS[i + 2] * r, h, SIN[i + 2] * r);
            }
        }
    }

    /** A box centred on {@code u, w} with its floor at {@code h}, turned by {@code turn} radians. */
    static void box(SkyBrush brush, SkyLight light, double u, double h, double halfU, double height, double halfW, double turn, int colour, float alpha) {
        double c = Math.cos(turn);
        double s = Math.sin(turn);
        double[][] corners = {{-halfU, -halfW}, {halfU, -halfW}, {halfU, halfW}, {-halfU, halfW}};
        for (int i = 0; i < 4; i++) {
            double[] p = corners[i];
            double[] q = corners[(i + 1) % 4];
            double pu = u + p[0] * c - p[1] * s;
            double pw = p[0] * s + p[1] * c;
            double qu = u + q[0] * c - q[1] * s;
            double qw = q[0] * s + q[1] * c;
            double nu = (pu + qu) / 2 - u;
            double nw = (pw + qw) / 2;
            double length = Math.sqrt(nu * nu + nw * nw);
            if (brush.facesCamera(pu, h, pw, nu, 0, nw)) {
                quad(brush, light, colour, shade(nu / length, 0, nw / length), alpha, pu, h, pw, qu, h, qw, qu, h + height, qw, pu, h + height, pw);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            double y = side < 0 ? h : h + height;
            if (brush.facesCamera(u, y, 0, 0, side, 0)) {
                double[] a = turned(corners[0], c, s);
                double[] b = turned(corners[1], c, s);
                double[] d = turned(corners[2], c, s);
                double[] e = turned(corners[3], c, s);
                quad(brush, light, colour, side < 0 ? 0.45F : 1, alpha, u + a[0], y, a[1], u + b[0], y, b[1], u + d[0], y, d[1], u + e[0], y, e[1]);
            }
        }
    }

    private static double[] turned(double[] p, double c, double s) {
        return new double[]{p[0] * c - p[1] * s, p[0] * s + p[1] * c};
    }

    private static float shade(double nu, double nh, double nw) {
        double length = Math.sqrt(nu * nu + nh * nh + nw * nw);
        return (float) (0.55 + 0.45 * LaunchMotion.clamp((nu * -0.55 + nh * 0.6 - nw * 0.58) / length + 0.25));
    }

    private static void quad(SkyBrush brush, SkyLight light, int colour, float shade, float alpha, double... p) {
        float r = (colour >> 16 & 255) / 255F * shade * light.r;
        float g = (colour >> 8 & 255) / 255F * shade * light.g;
        float b = (colour & 255) / 255F * shade * light.b;
        for (int i = 0; i < 12; i += 3) {
            brush.vertex(p[i], p[i + 1], p[i + 2], r, g, b, alpha);
        }
    }
}
