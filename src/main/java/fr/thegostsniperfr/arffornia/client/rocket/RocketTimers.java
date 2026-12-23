package fr.thegostsniperfr.arffornia.client.rocket;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/**
 * Processor and graphics card time of the whole frame and of each part of the show, only while something measures.
 * The card writes a clock stamp when it reaches each mark; stamps are read some frames later, so reading never waits.
 */
final class RocketTimers {
    enum Mark { FRAME, MODEL, SMOKE, GLOW }

    private static final int FRAMES = 8, MARKS = Mark.values().length;
    static boolean on;
    /** Milliseconds, one line per frame measured: processor of each mark, then card of each mark. */
    private static double[] results = new double[1 << 14];
    private static int lines;
    private static int[] queries;
    private static final long[][] cpuBegan = new long[FRAMES][MARKS];
    private static final double[][] cpu = new double[FRAMES][MARKS];
    private static final boolean[][] marked = new boolean[FRAMES][MARKS];
    private static final boolean[] pending = new boolean[FRAMES];
    private static int frame;
    private static boolean open;

    private RocketTimers() {
    }

    static boolean cardClock() {
        return GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_timer_query;
    }

    static void start() {
        on = true;
        lines = 0;
        open = false;
        java.util.Arrays.fill(pending, false);
    }

    static void stop() {
        on = false;
        open = false;
    }

    static void beginFrame() {
        if (!on || !cardClock()) {
            return;
        }
        if (queries == null) {
            queries = new int[FRAMES * MARKS * 2];
            GL15.glGenQueries(queries);
        }
        frame = (frame + 1) % FRAMES;
        if (pending[frame]) {
            collect(frame);
        }
        java.util.Arrays.fill(marked[frame], false);
        java.util.Arrays.fill(cpu[frame], 0);
        open = true;
        begin(Mark.FRAME);
    }

    static void endFrame() {
        if (open) {
            end(Mark.FRAME);
            pending[frame] = true;
            open = false;
        }
    }

    static void begin(Mark mark) {
        if (open) {
            cpuBegan[frame][mark.ordinal()] = System.nanoTime();
            GL33.glQueryCounter(queries[(frame * MARKS + mark.ordinal()) * 2], GL33.GL_TIMESTAMP);
            marked[frame][mark.ordinal()] = true;
        }
    }

    static void end(Mark mark) {
        if (open) {
            GL33.glQueryCounter(queries[(frame * MARKS + mark.ordinal()) * 2 + 1], GL33.GL_TIMESTAMP);
            cpu[frame][mark.ordinal()] = (System.nanoTime() - cpuBegan[frame][mark.ordinal()]) / 1e6;
        }
    }

    private static void collect(int f) {
        pending[f] = false;
        int last = queries[(f * MARKS + Mark.FRAME.ordinal()) * 2 + 1];
        if (GL15.glGetQueryObjecti(last, GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
            return;
        }
        if ((lines + 1) * MARKS * 2 > results.length) {
            results = java.util.Arrays.copyOf(results, results.length * 2);
        }
        for (int m = 0; m < MARKS; m++) {
            int q = (f * MARKS + m) * 2;
            results[lines * MARKS * 2 + m] = cpu[f][m];
            results[lines * MARKS * 2 + MARKS + m] = marked[f][m]
                    ? (GL33.glGetQueryObjectui64(queries[q + 1], GL15.GL_QUERY_RESULT) - GL33.glGetQueryObjectui64(queries[q], GL15.GL_QUERY_RESULT)) / 1e6 : 0;
        }
        lines++;
    }

    static int frames() {
        return lines;
    }

    /** The middle value, which a stray hitch does not move. */
    static double median(Mark mark, boolean card) {
        return quantile(mark, card, 0.5);
    }

    static double quantile(Mark mark, boolean card, double q) {
        if (lines == 0) {
            return Double.NaN;
        }
        double[] v = new double[lines];
        for (int i = 0; i < lines; i++) {
            v[i] = results[i * MARKS * 2 + mark.ordinal() + (card ? MARKS : 0)];
        }
        java.util.Arrays.sort(v);
        return v[(int) Math.min(lines - 1, lines * q)];
    }

    static String report() {
        StringBuilder line = new StringBuilder();
        for (Mark mark : Mark.values()) {
            line.append(String.format(java.util.Locale.ROOT, " %s_cpu=%.3f %s_gpu=%.3f", mark.name().toLowerCase(java.util.Locale.ROOT), median(mark, false),
                    mark.name().toLowerCase(java.util.Locale.ROOT), median(mark, true)));
        }
        return line.toString();
    }
}
