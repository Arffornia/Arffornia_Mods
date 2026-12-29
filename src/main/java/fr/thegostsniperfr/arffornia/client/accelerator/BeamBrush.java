package fr.thegostsniperfr.arffornia.client.accelerator;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

/**
 * Soft light strokes facing the camera: a ribbon is bright on its centre line and fades to nothing at its edges, a dot
 * fades from its centre, so layered strokes read as glow rather than flat strips. Coordinates are relative to the
 * renderer's origin, like the camera's. Allocation-free: it is called a few thousand times per frame for a big ring.
 */
public final class BeamBrush {
    private static final int DOT_SIDES = 10;
    private static final float[] DOT_COS = new float[DOT_SIDES + 1];
    private static final float[] DOT_SIN = new float[DOT_SIDES + 1];

    static {
        for (int i = 0; i <= DOT_SIDES; i++) {
            DOT_COS[i] = (float) Math.cos(Math.PI * 2 * i / DOT_SIDES);
            DOT_SIN[i] = (float) Math.sin(Math.PI * 2 * i / DOT_SIDES);
        }
    }

    private final VertexConsumer out;
    private final Matrix4f matrix;
    private final float camX;
    private final float camY;
    private final float camZ;
    private int quads;

    public BeamBrush(VertexConsumer out, Matrix4f matrix, float camX, float camY, float camZ) {
        this.out = out;
        this.matrix = matrix;
        this.camX = camX;
        this.camY = camY;
        this.camZ = camZ;
    }

    float camX() {
        return camX;
    }

    float camY() {
        return camY;
    }

    float camZ() {
        return camZ;
    }

    int quads() {
        return quads;
    }

    public float distance(float x, float y, float z) {
        float dx = x - camX;
        float dy = y - camY;
        float dz = z - camZ;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** A ribbon from a to b, half-width and alpha given at each end, faded to nothing at its two edges. */
    public void ribbon(float ax, float ay, float az, float bx, float by, float bz, float wa, float wb,
                float r, float g, float b, float alphaA, float alphaB) {
        if (alphaA <= 0.003F && alphaB <= 0.003F) {
            return;
        }
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float sax = dy * (az - camZ) - dz * (ay - camY);
        float say = dz * (ax - camX) - dx * (az - camZ);
        float saz = dx * (ay - camY) - dy * (ax - camX);
        float la = (float) Math.sqrt(sax * sax + say * say + saz * saz);
        float sbx = dy * (bz - camZ) - dz * (by - camY);
        float sby = dz * (bx - camX) - dx * (bz - camZ);
        float sbz = dx * (by - camY) - dy * (bx - camX);
        float lb = (float) Math.sqrt(sbx * sbx + sby * sby + sbz * sbz);
        if (la < 1.0E-6F || lb < 1.0E-6F) {
            return;
        }
        float ka = wa / la;
        float kb = wb / lb;
        sax *= ka;
        say *= ka;
        saz *= ka;
        sbx *= kb;
        sby *= kb;
        sbz *= kb;
        vertex(ax - sax, ay - say, az - saz, r, g, b, 0);
        vertex(ax, ay, az, r, g, b, alphaA);
        vertex(bx, by, bz, r, g, b, alphaB);
        vertex(bx - sbx, by - sby, bz - sbz, r, g, b, 0);
        vertex(ax, ay, az, r, g, b, alphaA);
        vertex(ax + sax, ay + say, az + saz, r, g, b, 0);
        vertex(bx + sbx, by + sby, bz + sbz, r, g, b, 0);
        vertex(bx, by, bz, r, g, b, alphaB);
        quads += 2;
    }

    /** A glow facing the camera, {@code alpha} at its centre and nothing at {@code radius}. */
    public void dot(float x, float y, float z, float radius, float r, float g, float b, float alpha) {
        if (alpha <= 0.003F || radius <= 0) {
            return;
        }
        float fx = x - camX;
        float fy = y - camY;
        float fz = z - camZ;
        float rx = fz;
        float rz = -fx;
        float rl = (float) Math.sqrt(rx * rx + rz * rz);
        if (rl < 1.0E-6F) {
            rx = 1;
            rz = 0;
        } else {
            rx /= rl;
            rz /= rl;
        }
        float ux = -rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy;
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (ul < 1.0E-6F) {
            return;
        }
        ux /= ul;
        uy /= ul;
        uz /= ul;
        for (int i = 0; i < DOT_SIDES; i++) {
            float c0 = DOT_COS[i] * radius;
            float s0 = DOT_SIN[i] * radius;
            float c1 = DOT_COS[i + 1] * radius;
            float s1 = DOT_SIN[i + 1] * radius;
            vertex(x, y, z, r, g, b, alpha);
            vertex(x + rx * c0 + ux * s0, y + uy * s0, z + rz * c0 + uz * s0, r, g, b, 0);
            vertex(x + rx * c1 + ux * s1, y + uy * s1, z + rz * c1 + uz * s1, r, g, b, 0);
            vertex(x, y, z, r, g, b, alpha);
        }
        quads += DOT_SIDES;
    }

    /** A flat square facing the camera, upright like the game's own particles: {@code half} is half its side. */
    public void square(float x, float y, float z, float half, float r, float g, float b, float alpha) {
        float fx = x - camX;
        float fy = y - camY;
        float fz = z - camZ;
        float rl = (float) Math.sqrt(fz * fz + fx * fx);
        float length = (float) Math.sqrt(rl * rl + fy * fy);
        if (alpha <= 0.003F || rl < 1.0E-6F) {
            return;
        }
        float rx = fz / rl * half;
        float rz = -fx / rl * half;
        float ux = -fx * fy / (rl * length) * half;
        float uy = rl / length * half;
        float uz = -fz * fy / (rl * length) * half;
        vertex(x - rx - ux, y - uy, z - rz - uz, r, g, b, alpha);
        vertex(x + rx - ux, y - uy, z + rz - uz, r, g, b, alpha);
        vertex(x + rx + ux, y + uy, z + rz + uz, r, g, b, alpha);
        vertex(x - rx + ux, y + uy, z - rz + uz, r, g, b, alpha);
        quads++;
    }

    /** A flat disc facing the camera, {@code alpha} across and softened over its outer tenth. */
    public void disc(float x, float y, float z, float radius, float r, float g, float b, float alpha) {
        if (alpha <= 0.003F || radius <= 0) {
            return;
        }
        float fx = x - camX;
        float fy = y - camY;
        float fz = z - camZ;
        float rl = (float) Math.sqrt(fz * fz + fx * fx);
        if (rl < 1.0E-6F) {
            return;
        }
        float rx = fz / rl;
        float rz = -fx / rl;
        float ux = -rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy;
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul;
        uy /= ul;
        uz /= ul;
        int sides = 24;
        float inner = radius * 0.9F;
        for (int i = 0; i < sides; i++) {
            float a0 = (float) (Math.PI * 2 * i / sides);
            float a1 = (float) (Math.PI * 2 * (i + 1) / sides);
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            vertex(x, y, z, r, g, b, alpha);
            vertex(x + (rx * c0 + ux * s0) * inner, y + uy * s0 * inner, z + (rz * c0 + uz * s0) * inner, r, g, b, alpha);
            vertex(x + (rx * c1 + ux * s1) * inner, y + uy * s1 * inner, z + (rz * c1 + uz * s1) * inner, r, g, b, alpha);
            vertex(x, y, z, r, g, b, alpha);
            vertex(x + (rx * c0 + ux * s0) * inner, y + uy * s0 * inner, z + (rz * c0 + uz * s0) * inner, r, g, b, alpha);
            vertex(x + (rx * c0 + ux * s0) * radius, y + uy * s0 * radius, z + (rz * c0 + uz * s0) * radius, r, g, b, 0);
            vertex(x + (rx * c1 + ux * s1) * radius, y + uy * s1 * radius, z + (rz * c1 + uz * s1) * radius, r, g, b, 0);
            vertex(x + (rx * c1 + ux * s1) * inner, y + uy * s1 * inner, z + (rz * c1 + uz * s1) * inner, r, g, b, alpha);
        }
        quads += sides * 2;
    }

    private void vertex(float x, float y, float z, float r, float g, float b, float a) {
        out.addVertex(matrix, x, y, z).setColor(r, g, b, Math.min(1, a));
    }
}
