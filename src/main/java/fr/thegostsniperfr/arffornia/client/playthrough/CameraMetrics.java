package fr.thegostsniperfr.arffornia.client.playthrough;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Per rendered frame of one tutorial cinematic ({@code TutorialCamera}): where the camera was, when, in which shot, and
 * whether the first-person hand was drawn. A cut between two shots is counted, never measured as a jump. Only
 * measures; the cinematic itself is not touched.
 */
final class CameraMetrics {
    private record Frame(long nanos, Vec3 pos, int shot) {
    }

    private final String label;

    CameraMetrics(String label) {
        this.label = label;
    }

    private final List<Frame> frames = new ArrayList<>();
    private int handFrames;
    private boolean handThisFrame;
    private boolean finished;

    synchronized void frame(long nanos, Vec3 pos, int shot) {
        if (handThisFrame) {
            handFrames++;
        }
        handThisFrame = false;
        frames.add(new Frame(nanos, pos, shot));
    }

    synchronized boolean finished() {
        return finished;
    }

    synchronized void handRendered() {
        handThisFrame = true;
    }

    synchronized boolean recorded() {
        return !frames.isEmpty();
    }

    synchronized void finish() {
        if (handThisFrame) {
            handFrames++;
            handThisFrame = false;
        }
        finished = true;
    }

    synchronized JsonObject summary() {
        JsonObject out = new JsonObject();
        out.addProperty("cinematic", label);
        out.addProperty("frames", frames.size());
        out.addProperty("finished", finished);
        if (frames.size() < 3) {
            return out;
        }
        double durationS = (frames.getLast().nanos() - frames.getFirst().nanos()) / 1e9;
        List<Double> speeds = new ArrayList<>();
        List<Double> frameMs = new ArrayList<>();
        int still = 0;
        int back = 0;
        int cuts = 0;
        double maxStep = 0;
        double path = 0;
        for (int i = 1; i < frames.size(); i++) {
            Frame a = frames.get(i - 1);
            Frame b = frames.get(i);
            if (a.shot() != b.shot()) {
                cuts++;
                continue;
            }
            double dt = (b.nanos() - a.nanos()) / 1e9;
            Vec3 step = b.pos().subtract(a.pos());
            double d = step.length();
            path += d;
            maxStep = Math.max(maxStep, d);
            frameMs.add(dt * 1000);
            if (d < 1e-6) {
                still++;
            }
            if (i >= 2 && frames.get(i - 2).shot() == b.shot()) {
                Vec3 before = a.pos().subtract(frames.get(i - 2).pos());
                if (before.lengthSqr() > 1e-12 && step.lengthSqr() > 1e-12 && before.dot(step) < 0) {
                    back++;
                }
            }
            if (dt > 0) {
                speeds.add(d / dt);
            }
        }
        double mean = speeds.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double variance = speeds.stream().mapToDouble(v -> (v - mean) * (v - mean)).average().orElse(0);
        double jerk = 0;
        for (int i = 1; i < speeds.size(); i++) {
            jerk += Math.pow(speeds.get(i) - speeds.get(i - 1), 2);
        }
        double frameMean = frameMs.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        out.addProperty("duration_s", round(durationS));
        out.addProperty("fps", round(frames.size() / Math.max(1e-6, durationS)));
        out.addProperty("frame_ms_mean", round(frameMean));
        out.addProperty("frame_ms_max", round(frameMs.stream().mapToDouble(Double::doubleValue).max().orElse(0)));
        out.addProperty("path_blocks", round(path));
        out.addProperty("speed_mean_bps", round(mean));
        out.addProperty("speed_stddev_bps", round(Math.sqrt(variance)));
        out.addProperty("speed_cv", round(mean > 0 ? Math.sqrt(variance) / mean : 0));
        out.addProperty("speed_change_rms_bps", round(Math.sqrt(jerk / Math.max(1, speeds.size() - 1))));
        out.addProperty("max_step_blocks", round(maxStep));
        out.addProperty("frames_not_moved", still);
        out.addProperty("frames_jumped_back", back);
        out.addProperty("cuts", cuts);
        out.addProperty("hand_rendered_frames", handFrames);
        JsonArray samples = new JsonArray();
        for (Frame frame : frames) {
            JsonArray row = new JsonArray();
            row.add(round((frame.nanos() - frames.getFirst().nanos()) / 1e6));
            row.add(round(frame.pos().x));
            row.add(round(frame.pos().y));
            row.add(round(frame.pos().z));
            samples.add(row);
        }
        out.add("samples_ms_x_y_z", samples);
        return out;
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
