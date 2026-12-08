package fr.thegostsniperfr.arffornia.client.tutorial;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The walk from the player to a step's target: a breadth-first search over the blocks a player can stand in, and the
 * points of the guidance trail along it. Pure, so it is tested without a world; {@link TutorialTrail} feeds it the level.
 */
public final class TrailPath {
    /** Where a player can stand: the block and the one above it are free, the one below holds them. */
    @FunctionalInterface
    public interface Grid {
        boolean standable(int x, int y, int z);
    }

    public record Point(double x, double y, double z) {
    }

    static final int MAX_NODES = 8000;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private TrailPath() {
    }

    /**
     * Block centres (at foot level) from the start to the first block within {@code reach} of the target box,
     * horizontally, and at most 3 blocks above or below it; empty when no walk is found within {@code radius}.
     */
    public static List<Point> find(Grid grid, int sx, int sy, int sz, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
                                   double reach, int radius) {
        long start = key(sx, sy, sz);
        Map<Long, Long> parent = new HashMap<>();
        parent.put(start, start);
        ArrayDeque<int[]> open = new ArrayDeque<>();
        open.add(new int[] {sx, sy, sz});
        while (!open.isEmpty() && parent.size() < MAX_NODES) {
            int[] at = open.poll();
            if (reaches(at, minX, minY, minZ, maxX, maxY, maxZ, reach)) {
                return walk(parent, key(at[0], at[1], at[2]));
            }
            for (int[] step : STEPS) {
                int nx = at[0] + step[0];
                int nz = at[2] + step[1];
                if (Math.abs(nx - sx) > radius || Math.abs(nz - sz) > radius) {
                    continue;
                }
                for (int dy : new int[] {0, 1, -1}) {
                    int ny = at[1] + dy;
                    long k = key(nx, ny, nz);
                    if (!parent.containsKey(k) && grid.standable(nx, ny, nz)) {
                        parent.put(k, key(at[0], at[1], at[2]));
                        open.add(new int[] {nx, ny, nz});
                        break;
                    }
                }
            }
        }
        return List.of();
    }

    private static boolean reaches(int[] at, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, double reach) {
        double cx = at[0] + 0.5;
        double cz = at[2] + 0.5;
        double dx = Math.max(0, Math.max(minX - cx, cx - maxX));
        double dz = Math.max(0, Math.max(minZ - cz, cz - maxZ));
        return dx * dx + dz * dz <= reach * reach && at[1] >= minY - 3 && at[1] <= maxY + 3;
    }

    private static List<Point> walk(Map<Long, Long> parent, long end) {
        List<Point> points = new ArrayList<>();
        long at = end;
        while (true) {
            points.add(new Point(x(at) + 0.5, y(at), z(at) + 0.5));
            long up = parent.get(at);
            if (up == at) {
                break;
            }
            at = up;
        }
        Collections.reverse(points);
        return points;
    }

    public static double length(List<Point> path) {
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += distance(path.get(i - 1), path.get(i));
        }
        return total;
    }

    /** The point at {@code s} blocks along the path, clamped to its ends. */
    public static Point at(List<Point> path, double s) {
        if (path.size() == 1 || s <= 0) {
            return path.getFirst();
        }
        double left = s;
        for (int i = 1; i < path.size(); i++) {
            Point a = path.get(i - 1);
            Point b = path.get(i);
            double d = distance(a, b);
            if (left <= d) {
                double t = d == 0 ? 0 : left / d;
                return new Point(a.x() + (b.x() - a.x()) * t, a.y() + (b.y() - a.y()) * t, a.z() + (b.z() - a.z()) * t);
            }
            left -= d;
        }
        return path.getLast();
    }

    /** A mote of the trail: where along the path, and how visible (fades in near the player and out near the end). */
    public record Mote(double s, float alpha) {
    }

    /**
     * The motes drifting toward the target at {@code seconds}: {@code spacing} blocks apart, moving at {@code speed}
     * blocks per second, from 1 block in front of the player to {@code maxLength} blocks or the end of the path.
     */
    public static List<Mote> motes(double pathLength, double seconds, double spacing, double speed, double maxLength) {
        double from = 1.0;
        double to = Math.min(pathLength - 0.6, maxLength);
        List<Mote> motes = new ArrayList<>();
        if (to <= from) {
            return motes;
        }
        double phase = (seconds * speed) % spacing;
        for (double s = from + phase; s <= to; s += spacing) {
            float in = (float) Math.min(1, (s - from) / 1.5);
            float out = (float) Math.min(1, (to - s) / 2.0);
            motes.add(new Mote(s, Math.max(0, Math.min(in, out))));
        }
        return motes;
    }

    private static double distance(Point a, Point b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        double dz = a.z() - b.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private static int x(long key) {
        return (int) (key >> 38) << 6 >> 6;
    }

    private static int z(long key) {
        return (int) ((key >> 12) & 0x3FFFFFF) << 6 >> 6;
    }

    private static int y(long key) {
        return (int) (key & 0xFFF) << 20 >> 20;
    }
}
