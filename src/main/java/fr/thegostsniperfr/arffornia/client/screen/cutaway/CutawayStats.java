package fr.thegostsniperfr.arffornia.client.screen.cutaway;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/**
 * SPIKE: per-frame cost of the cutaway viewport, written by the scene harness next to the frame times. CPU time and
 * render-thread allocations cover the model, its glow layer, the flush and the locator items; GPU time comes from a
 * {@code GL_TIME_ELAPSED} query around the flush, read four frames later so it never stalls the pipeline. Records only
 * while the scene harness times frames: vanilla runs its own {@code GL_TIME_ELAPSED} query while F3 is open, and GL
 * allows one active query per target.
 */
public final class CutawayStats {
    private static final int CAPACITY = 8192;
    private static final int QUERIES = 4;
    private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    private static final long[] cpuNanos = new long[CAPACITY];
    private static final long[] gpuNanos = new long[CAPACITY];
    private static final long[] allocBytes = new long[CAPACITY];
    private static int cpuCount;
    private static int gpuCount;
    private static int allocCount;
    private static int[] queries;
    private static final boolean[] pending = new boolean[QUERIES];
    private static int queryIndex;
    private static long started;
    private static long allocStarted;
    /** Set by the scene harness for the frames it times. */
    public static boolean recording;

    private CutawayStats() {
    }

    public static long allocatedBytes() {
        return THREADS.getCurrentThreadAllocatedBytes();
    }

    static void begin() {
        if (!recording) {
            return;
        }
        allocStarted = allocatedBytes();
        started = System.nanoTime();
    }

    static void beginGpu() {
        if (!recording) {
            return;
        }
        if (queries == null) {
            queries = new int[QUERIES];
            for (int i = 0; i < QUERIES; i++) {
                queries[i] = GL15.glGenQueries();
            }
        }
        int slot = queryIndex % QUERIES;
        if (pending[slot]) {
            long elapsed = GL33.glGetQueryObjecti64(queries[slot], GL15.GL_QUERY_RESULT);
            if (gpuCount < CAPACITY) {
                gpuNanos[gpuCount++] = elapsed;
            }
        }
        GL15.glBeginQuery(GL33.GL_TIME_ELAPSED, queries[slot]);
    }

    static void endGpu() {
        if (!recording) {
            return;
        }
        GL15.glEndQuery(GL33.GL_TIME_ELAPSED);
        pending[queryIndex % QUERIES] = true;
        queryIndex++;
    }

    static void end() {
        if (!recording) {
            return;
        }
        long nanos = System.nanoTime() - started;
        long bytes = allocatedBytes() - allocStarted;
        if (cpuCount < CAPACITY) {
            cpuNanos[cpuCount++] = nanos;
        }
        if (allocCount < CAPACITY) {
            allocBytes[allocCount++] = bytes;
        }
    }

    /** One line for {@code fps.txt}, then the counters start over; empty when the viewport never drew. */
    public static String drain() {
        if (cpuCount == 0) {
            return "";
        }
        String line = String.format(Locale.ROOT, " viewport_cpu_median_ms=%.3f viewport_cpu_p95_ms=%.3f viewport_gpu_median_ms=%.3f viewport_gpu_p95_ms=%.3f viewport_alloc_median_kb=%.1f viewport_frames=%d",
                pct(cpuNanos, cpuCount, 0.5) / 1e6, pct(cpuNanos, cpuCount, 0.95) / 1e6,
                pct(gpuNanos, gpuCount, 0.5) / 1e6, pct(gpuNanos, gpuCount, 0.95) / 1e6,
                pct(allocBytes, allocCount, 0.5) / 1024.0, cpuCount);
        cpuCount = 0;
        gpuCount = 0;
        allocCount = 0;
        return line;
    }

    public static void reset() {
        Arrays.fill(pending, false);
        cpuCount = 0;
        gpuCount = 0;
        allocCount = 0;
    }

    private static double pct(long[] values, int count, double q) {
        if (count == 0) {
            return 0;
        }
        long[] sorted = Arrays.copyOf(values, count);
        Arrays.sort(sorted);
        return sorted[Math.min(count - 1, (int) (count * q))];
    }
}
