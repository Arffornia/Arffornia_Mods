package fr.thegostsniperfr.arffornia.client.star;

import org.lwjgl.opengl.GL33C;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Spike: GPU and CPU time of one pass, by timestamp queries read back when ready, so timing never stalls the frame. */
public final class GpuTimer {
    /** Reading a query back can stall the driver, so whole-frame times are only fair with this off. */
    public static boolean on;

    private record Pending(int start, int end) {
    }

    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private final List<Long> gpuNanos = new ArrayList<>();
    private final List<Long> cpuNanos = new ArrayList<>();
    private int start;
    private long cpuStart;

    public void begin() {
        if (on) {
            start = GL33C.glGenQueries();
            GL33C.glQueryCounter(start, GL33C.GL_TIMESTAMP);
            cpuStart = System.nanoTime();
        }
    }

    public void end() {
        if (!on) {
            return;
        }
        cpuNanos.add(System.nanoTime() - cpuStart);
        int end = GL33C.glGenQueries();
        GL33C.glQueryCounter(end, GL33C.GL_TIMESTAMP);
        pending.add(new Pending(start, end));
        while (!pending.isEmpty() && GL33C.glGetQueryObjecti(pending.peek().end, GL33C.GL_QUERY_RESULT_AVAILABLE) != 0) {
            Pending done = pending.poll();
            gpuNanos.add(GL33C.glGetQueryObjecti64(done.end, GL33C.GL_QUERY_RESULT) - GL33C.glGetQueryObjecti64(done.start, GL33C.GL_QUERY_RESULT));
            GL33C.glDeleteQueries(done.start);
            GL33C.glDeleteQueries(done.end);
        }
    }

    public String take() {
        String line = "runs=" + gpuNanos.size() + " gpu_median_us=" + median(gpuNanos) + " cpu_median_us=" + median(cpuNanos);
        gpuNanos.clear();
        cpuNanos.clear();
        return line;
    }

    private static double median(List<Long> values) {
        return values.isEmpty() ? 0 : values.stream().sorted().toList().get(values.size() / 2) / 1000.0;
    }
}
