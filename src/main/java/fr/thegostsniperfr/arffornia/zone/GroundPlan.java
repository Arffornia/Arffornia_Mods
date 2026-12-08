package fr.thegostsniperfr.arffornia.zone;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Where the ground goes around a zone placed on unknown terrain, without touching the world: the zone's footprint keeps
 * its own ground, and a blend ring of {@code margin} columns around it is graded from the footprint's edge height to
 * the terrain's height, so the build neither floats on a platform nor stands in a cut cliff. The grid covers the zone
 * plus {@code margin} columns on every side; index {@code (i, j)} is world column {@code origin + (i - margin, j - margin)}.
 */
public final class GroundPlan {
    public static final int OUTSIDE = Integer.MIN_VALUE;
    public static final int CLIFF = 3;

    private final int width;
    private final int depth;
    private final int margin;
    private final int[] surface;
    private final int[] terrain;
    private final float[] distance;
    private final int[] target;

    private GroundPlan(int width, int depth, int margin, int[] surface, int[] terrain, float[] distance, int[] target) {
        this.width = width;
        this.depth = depth;
        this.margin = margin;
        this.surface = surface;
        this.terrain = terrain;
        this.distance = distance;
        this.target = target;
    }

    /**
     * @param zoneSurface world y of the zone's ground per zone column ({@code [z][x]}), {@link #OUTSIDE} off the footprint
     * @param terrain     world y of the natural ground top per grid column ({@code [j * width + i]}), before placement
     */
    public static GroundPlan of(int[][] zoneSurface, int margin, int[] terrain) {
        int sz = zoneSurface.length;
        int sx = sz == 0 ? 0 : zoneSurface[0].length;
        int width = sx + 2 * margin;
        int depth = sz + 2 * margin;
        if (terrain.length != width * depth) {
            throw new IllegalArgumentException("terrain has " + terrain.length + " columns, expected " + width * depth);
        }
        int[] surface = new int[width * depth];
        Arrays.fill(surface, OUTSIDE);
        int[] source = new int[width * depth];
        Arrays.fill(source, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int z = 0; z < sz; z++) {
            for (int x = 0; x < sx; x++) {
                if (zoneSurface[z][x] != OUTSIDE) {
                    int index = (z + margin) * width + x + margin;
                    surface[index] = zoneSurface[z][x];
                    source[index] = index;
                    queue.add(index);
                }
            }
        }
        float[] distance = new float[width * depth];
        Arrays.fill(distance, Float.MAX_VALUE);
        for (int index : queue) {
            distance[index] = 0;
        }
        while (!queue.isEmpty()) {
            int index = queue.poll();
            int i = index % width;
            int j = index / width;
            for (int dj = -1; dj <= 1; dj++) {
                for (int di = -1; di <= 1; di++) {
                    int ni = i + di;
                    int nj = j + dj;
                    if ((di == 0 && dj == 0) || ni < 0 || nj < 0 || ni >= width || nj >= depth) {
                        continue;
                    }
                    int next = nj * width + ni;
                    int from = source[index];
                    float d = (float) Math.hypot(ni - from % width, nj - from / width);
                    if (d < distance[next] && d <= margin + 1) {
                        distance[next] = d;
                        source[next] = from;
                        queue.add(next);
                    }
                }
            }
        }
        int[] target = new int[width * depth];
        Arrays.fill(target, OUTSIDE);
        for (int index = 0; index < target.length; index++) {
            float d = distance[index];
            if (surface[index] != OUTSIDE || d > margin) {
                continue;
            }
            float t = d / (margin + 1);
            float s = t * t * (3 - 2 * t);
            int edge = surface[source[index]];
            target[index] = Math.round(edge + (terrain[index] - edge) * s);
        }
        return new GroundPlan(width, depth, margin, surface, terrain.clone(), distance, target);
    }

    public int width() {
        return width;
    }

    public int depth() {
        return depth;
    }

    public int margin() {
        return margin;
    }

    public boolean footprint(int i, int j) {
        return surface[j * width + i] != OUTSIDE;
    }

    public boolean ring(int i, int j) {
        return target[j * width + i] != OUTSIDE;
    }

    /** The footprint's own ground, the graded ground in the ring, else the untouched terrain. */
    public int ground(int i, int j) {
        int index = j * width + i;
        return surface[index] != OUTSIDE ? surface[index] : target[index] != OUTSIDE ? target[index] : terrain[index];
    }

    public int terrain(int i, int j) {
        return terrain[j * width + i];
    }

    public float distance(int i, int j) {
        return distance[j * width + i];
    }

    /** The footprint column touches a column outside it: its side may show above the terrain. */
    public boolean edge(int i, int j) {
        if (!footprint(i, j)) {
            return false;
        }
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int ni = i + d[0];
            int nj = j + d[1];
            if (ni < 0 || nj < 0 || ni >= width || nj >= depth || !footprint(ni, nj)) {
                return true;
            }
        }
        return false;
    }

    /** Largest height step to a 4-neighbour after grading: {@link #CLIFF} or more reads as a rock face, not a lawn. */
    public int steepness(int i, int j) {
        int here = ground(i, j);
        int steepest = 0;
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int ni = i + d[0];
            int nj = j + d[1];
            if (ni >= 0 && nj >= 0 && ni < width && nj < depth) {
                steepest = Math.max(steepest, Math.abs(ground(ni, nj) - here));
            }
        }
        return steepest;
    }

    static int hash(int x, int z) {
        int h = x * 73856093 ^ z * 19349663;
        h ^= h >>> 16;
        h *= 0x45D9F3B;
        h ^= h >>> 16;
        return h;
    }
}
