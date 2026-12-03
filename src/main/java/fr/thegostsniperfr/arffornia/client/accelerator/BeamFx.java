package fr.thegostsniperfr.arffornia.client.accelerator;

import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.BeamView;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.GuideView;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.RunState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The accelerator's light show (spec 022, "Visual and FX ideas"), as geometry only, so its cost can be measured
 * without a game: the beam along the ring, brightening with energy and coloured by stage; the pulse chasing round it
 * while it spins up, faster each lap; at each detector the collision flash, arcs and shock ring, and the event display
 * of curved tracks above it; a lost beam's flare out of the ring and its scorched trail; the ring dull red while it
 * cools down. Everything follows from the synced {@link BeamView} and the time, so nothing is sent per tick.
 */
final class BeamFx {
    static final float BEAM_FADE_START = 96;
    static final float BEAM_FADE_END = 176;
    static final float DETECTOR_FADE_START = 48;
    static final float DETECTOR_FADE_END = 112;
    /** The event display hangs this far above the detector's core, clear of its 5x5x5 shell. */
    static final float DISPLAY_HEIGHT = 6.2F;
    static final float DISPLAY_RADIUS = 3.0F;
    static final int FLARE_TICKS = 30;
    static final int SOOT_TICKS = 120;
    private static final float PIECE = 3.0F;
    private static final float SPEED_FULL = 5.0F;
    private static final int BUNCHES = 4;
    private static final float[][] TRACK_COLOURS = {
            {1.0F, 0.86F, 0.25F}, {0.35F, 0.95F, 1.0F}, {0.45F, 1.0F, 0.45F}, {1.0F, 0.45F, 0.9F}, {1.0F, 0.6F, 0.2F},
    };

    /** A beam's colours: its hot centre and its glow, and a dark core for the stage 11 beam. */
    record Palette(float[] core, float[] glow, boolean darkCore) {
    }

    private static final Palette SPECTROMETER = new Palette(new float[] {0.96F, 0.86F, 1.0F}, new float[] {0.62F, 0.22F, 1.0F}, false);
    private static final Palette CALORIMETER = new Palette(new float[] {0.85F, 1.0F, 1.0F}, new float[] {0.1F, 0.8F, 1.0F}, false);
    private static final Palette QUANTUM_TRAP = new Palette(new float[] {1.0F, 1.0F, 0.95F}, new float[] {1.0F, 0.84F, 0.5F}, false);
    private static final Palette VOID_ANALYSER = new Palette(new float[] {1.0F, 1.0F, 1.0F}, new float[] {0.85F, 0.88F, 1.0F}, true);
    private static final Palette SPIN = new Palette(new float[] {0.9F, 0.95F, 1.0F}, new float[] {0.45F, 0.65F, 1.0F}, false);
    private static final float[] LOSS_CORE = {1.0F, 0.95F, 0.75F};
    private static final float[] LOSS_GLOW = {1.0F, 0.32F, 0.08F};

    /** The ring as the client draws it: node centres in beam order (closed), arc lengths, detectors and their beam axis. */
    record Ring(BlockPos origin, float[] nodes, float[] arc, float length, float[] detectors, float[] axes) {
        int nodeCount() {
            return nodes.length / 3;
        }

        int detectorCount() {
            return detectors.length / 3;
        }
    }

    private BeamFx() {
    }

    static Ring ring(List<GuideView> guides, List<BlockPos> detectors, BlockPos origin) {
        int count = guides.size();
        float[] nodes = new float[count * 3];
        float[] arc = new float[count + 1];
        for (int i = 0; i < count; i++) {
            BlockPos from = guides.get(i).from();
            nodes[i * 3] = from.getX() - origin.getX() + 0.5F;
            nodes[i * 3 + 1] = from.getY() - origin.getY() + 0.5F;
            nodes[i * 3 + 2] = from.getZ() - origin.getZ() + 0.5F;
        }
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            float dx = nodes[j * 3] - nodes[i * 3];
            float dy = nodes[j * 3 + 1] - nodes[i * 3 + 1];
            float dz = nodes[j * 3 + 2] - nodes[i * 3 + 2];
            arc[i + 1] = arc[i] + (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        float[] detectorCentres = new float[detectors.size() * 3];
        float[] axes = new float[detectors.size() * 3];
        for (int d = 0; d < detectors.size(); d++) {
            BlockPos pos = detectors.get(d);
            float x = pos.getX() - origin.getX() + 0.5F;
            float y = pos.getY() - origin.getY() + 0.5F;
            float z = pos.getZ() - origin.getZ() + 0.5F;
            detectorCentres[d * 3] = x;
            detectorCentres[d * 3 + 1] = y;
            detectorCentres[d * 3 + 2] = z;
            nearestAxis(nodes, x, y, z, axes, d * 3);
        }
        return new Ring(origin.immutable(), nodes, arc, arc[count], detectorCentres, axes);
    }

    private static void nearestAxis(float[] nodes, float x, float y, float z, float[] out, int at) {
        int count = nodes.length / 3;
        float best = Float.MAX_VALUE;
        out[at] = 1;
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            float ax = nodes[i * 3];
            float ay = nodes[i * 3 + 1];
            float az = nodes[i * 3 + 2];
            float dx = nodes[j * 3] - ax;
            float dy = nodes[j * 3 + 1] - ay;
            float dz = nodes[j * 3 + 2] - az;
            float len2 = dx * dx + dy * dy + dz * dz;
            if (len2 == 0) {
                continue;
            }
            float t = Math.clamp(((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / len2, 0, 1);
            float px = ax + dx * t - x;
            float py = ay + dy * t - y;
            float pz = az + dz * t - z;
            float dist = px * px + py * py + pz * pz;
            if (dist < best) {
                best = dist;
                float len = (float) Math.sqrt(len2);
                out[at] = dx / len;
                out[at + 1] = dy / len;
                out[at + 2] = dz / len;
            }
        }
    }

    static Palette palette(@Nullable ResourceLocation detector) {
        if (detector == null) {
            return SPECTROMETER;
        }
        return switch (detector.getPath()) {
            case "calorimeter" -> CALORIMETER;
            case "quantum_trap" -> QUANTUM_TRAP;
            case "void_analyser" -> VOID_ANALYSER;
            default -> SPECTROMETER;
        };
    }

    // ---- the timeline ----------------------------------------------------------------------------------------------

    /** The beam energy as a fraction of the recipe's, at {@code now} (game ticks, with the partial tick). */
    static float energy(BeamView view, float now) {
        float age = now - view.since();
        return switch (view.run()) {
            case SPIN_UP -> {
                float span = view.spinEnd() - view.since();
                yield span <= 0 ? 1 : view.spinFrom() + (1 - view.spinFrom()) * Math.clamp(age / span, 0, 1);
            }
            case COLLIDING -> 1;
            case DUMP -> Math.max(0, 1 - age / InjectorBlockEntity.DUMP_SHOW_TICKS);
            default -> 0;
        };
    }

    /**
     * How far the spin-up pulse has travelled along a ring of {@code length} blocks. The rules make a spin-up last at
     * most about one lap of the beam, too short to read, so the pulse makes 2 to 6 laps of its own in that time,
     * starting slow and speeding up so each lap is faster than the last.
     */
    static float pulseDistance(BeamView view, float now, float length) {
        float t = Math.max(0, now - view.since());
        float span = view.spinEnd() - view.since();
        if (span <= 0) {
            return SPEED_FULL * t;
        }
        float laps = pulseLaps(span) * length;
        float u = Math.min(1, t / span);
        return laps * (0.25F * u + 0.75F * u * u) + laps * 1.75F / span * Math.max(0, t - span);
    }

    /** The pulse's speed in blocks per tick at {@code now}, which sets its tail. */
    static float pulseSpeed(BeamView view, float now, float length) {
        float span = view.spinEnd() - view.since();
        if (span <= 0) {
            return SPEED_FULL;
        }
        float u = Math.clamp((now - view.since()) / span, 0, 1);
        return pulseLaps(span) * length * (0.25F + 1.5F * u) / span;
    }

    private static float pulseLaps(float span) {
        return Math.clamp(span / 12, 2, 6);
    }

    /** The collision cycle under way at {@code now}, -1 before the first: collision {@code k} happens 20 (k + 1) ticks in. */
    static int cycle(BeamView view, float now) {
        if (view.run() != RunState.COLLIDING) {
            return -1;
        }
        return (int) Math.floor((now - view.since()) / InjectorBlockEntity.COLLISION_TICKS) - 1;
    }

    static float collisionAge(BeamView view, float now, int cycle) {
        return now - view.since() - InjectorBlockEntity.COLLISION_TICKS * (cycle + 1F);
    }

    static float fade(float distance, float start, float end) {
        return Math.clamp((end - distance) / (end - start), 0, 1);
    }

    // ---- glow ------------------------------------------------------------------------------------------------------

    /**
     * Everything additive. {@code detail} (1, 0.4 or 0 from the particle setting) thins the event display; {@code
     * active} says which detectors collide (loaded, of the recipe's type), or null for all.
     */
    static void glow(BeamBrush brush, Ring ring, BeamView view, float now, float detail, @Nullable boolean[] active) {
        switch (view.run()) {
            case SPIN_UP, COLLIDING, DUMP -> {
                float energy = energy(view, now);
                Palette palette = palette(view.detector());
                float[] core = mix(SPIN.core(), palette.core(), energy * energy);
                float[] glow = mix(SPIN.glow(), palette.glow(), energy * energy);
                beam(brush, ring, energy, core, glow, 1);
                if (view.run() == RunState.SPIN_UP) {
                    pulse(brush, ring, pulseDistance(view, now, ring.length()), Math.clamp(pulseSpeed(view, now, ring.length()) * 2.5F, 2, 24), energy, core, glow, true);
                } else if (view.run() == RunState.COLLIDING) {
                    float base = SPEED_FULL * (now - view.since());
                    for (int i = 0; i < BUNCHES; i++) {
                        pulse(brush, ring, base + ring.length() * i / BUNCHES, 4, 0.6F, core, glow, false);
                    }
                    collisions(brush, ring, view, now, detail, active, palette);
                }
            }
            case BEAM_LOSS -> loss(brush, ring, view, now);
            default -> {
            }
        }
    }

    /** The beam itself: a halo, a glow and a hot centre line, wider and brighter with energy, and a light at each pylon. */
    private static void beam(BeamBrush brush, Ring ring, float energy, float[] core, float[] glow, float alpha) {
        float halo = 0.45F + 0.9F * energy;
        float body = 0.16F + 0.22F * energy;
        float centre = 0.05F + 0.06F * energy;
        float bright = (0.18F + 0.82F * energy) * alpha;
        int count = ring.nodeCount();
        float[] n = ring.nodes();
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            float ax = n[i * 3];
            float ay = n[i * 3 + 1];
            float az = n[i * 3 + 2];
            float dx = n[j * 3] - ax;
            float dy = n[j * 3 + 1] - ay;
            float dz = n[j * 3 + 2] - az;
            float len = ring.arc()[i + 1] - ring.arc()[i];
            int pieces = Math.max(1, (int) Math.ceil(len / PIECE));
            float px = ax;
            float py = ay;
            float pz = az;
            float pd = brush.distance(px, py, pz);
            float pf = fade(pd, BEAM_FADE_START, BEAM_FADE_END);
            float pw = widen(pd);
            for (int p = 1; p <= pieces; p++) {
                float t = (float) p / pieces;
                float qx = ax + dx * t;
                float qy = ay + dy * t;
                float qz = az + dz * t;
                float qd = brush.distance(qx, qy, qz);
                float qf = fade(qd, BEAM_FADE_START, BEAM_FADE_END);
                float qw = widen(qd);
                if (pf > 0 || qf > 0) {
                    brush.ribbon(px, py, pz, qx, qy, qz, halo * (1 + pw) / 2, halo * (1 + qw) / 2, glow[0], glow[1], glow[2], 0.3F * bright * pf, 0.3F * bright * qf);
                    brush.ribbon(px, py, pz, qx, qy, qz, body * pw, body * qw, glow[0], glow[1], glow[2], 0.9F * bright * pf, 0.9F * bright * qf);
                    brush.ribbon(px, py, pz, qx, qy, qz, centre * pw, centre * qw, core[0], core[1], core[2], bright * pf, bright * qf);
                }
                px = qx;
                py = qy;
                pz = qz;
                pf = qf;
                pw = qw;
            }
            float nd = brush.distance(ax, ay, az);
            float nf = fade(nd, BEAM_FADE_START, BEAM_FADE_END);
            float nw = widen(nd);
            brush.dot(ax, ay, az, (0.7F + 0.9F * energy) * nw, glow[0], glow[1], glow[2], 0.65F * bright * nf);
            brush.dot(ax, ay, az, (0.22F + 0.18F * energy) * nw, core[0], core[1], core[2], bright * nf);
        }
    }

    /** Far beams keep about the same width on screen instead of thinning to a hairline. */
    private static float widen(float distance) {
        return 1 + Math.max(0, distance - 16) / 40;
    }

    /** A bright head with a comet tail behind it, {@code distance} along the ring. */
    private static void pulse(BeamBrush brush, Ring ring, float distance, float tail, float energy, float[] core, float[] glow, boolean lead) {
        float length = ring.length();
        if (length <= 0) {
            return;
        }
        float head = distance % length;
        float[] at = new float[3];
        float[] prev = new float[3];
        point(ring, head, at);
        float fade = fade(brush.distance(at[0], at[1], at[2]), BEAM_FADE_START, BEAM_FADE_END);
        if (fade <= 0) {
            return;
        }
        float size = lead ? 0.7F + 0.8F * energy : 0.55F;
        brush.dot(at[0], at[1], at[2], size * 2.2F, glow[0], glow[1], glow[2], 0.45F * fade);
        brush.dot(at[0], at[1], at[2], size, core[0], core[1], core[2], fade);
        int steps = 10;
        prev[0] = at[0];
        prev[1] = at[1];
        prev[2] = at[2];
        for (int k = 1; k <= steps; k++) {
            float back = head - tail * k / steps;
            point(ring, back < 0 ? back + length : back, at);
            float a0 = 1 - (k - 1F) / steps;
            float a1 = 1 - (float) k / steps;
            brush.ribbon(prev[0], prev[1], prev[2], at[0], at[1], at[2], size * 0.5F * a0, size * 0.5F * a1,
                    core[0], core[1], core[2], 0.85F * a0 * fade, 0.85F * a1 * fade);
            brush.ribbon(prev[0], prev[1], prev[2], at[0], at[1], at[2], size * 1.2F * a0, size * 1.2F * a1,
                    glow[0], glow[1], glow[2], 0.4F * a0 * fade, 0.4F * a1 * fade);
            prev[0] = at[0];
            prev[1] = at[1];
            prev[2] = at[2];
        }
    }

    /** The point {@code s} blocks along the ring from the Injector, into {@code out}. */
    static void point(Ring ring, float s, float[] out) {
        float[] arc = ring.arc();
        int count = ring.nodeCount();
        int lo = 0;
        int hi = count - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (arc[mid] <= s) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        int i = lo;
        int j = (i + 1) % count;
        float span = arc[i + 1] - arc[i];
        float t = span <= 0 ? 0 : Math.clamp((s - arc[i]) / span, 0, 1);
        float[] n = ring.nodes();
        out[0] = n[i * 3] + (n[j * 3] - n[i * 3]) * t;
        out[1] = n[i * 3 + 1] + (n[j * 3 + 1] - n[i * 3 + 1]) * t;
        out[2] = n[i * 3 + 2] + (n[j * 3 + 2] - n[i * 3 + 2]) * t;
    }

    // ---- collisions and the event display --------------------------------------------------------------------------

    private static void collisions(BeamBrush brush, Ring ring, BeamView view, float now, float detail, @Nullable boolean[] active, Palette palette) {
        int cycle = cycle(view, now);
        if (cycle < 0) {
            return;
        }
        float age = collisionAge(view, now, cycle);
        for (int d = 0; d < ring.detectorCount(); d++) {
            if (active != null && (d >= active.length || !active[d])) {
                continue;
            }
            float x = ring.detectors()[d * 3];
            float y = ring.detectors()[d * 3 + 1];
            float z = ring.detectors()[d * 3 + 2];
            float fade = fade(brush.distance(x, y, z), DETECTOR_FADE_START, DETECTOR_FADE_END);
            if (fade <= 0) {
                continue;
            }
            long seed = seed(x, y, z, cycle);
            flash(brush, x, y, z, ring.axes(), d * 3, age, seed, palette, fade);
            eventDisplay(brush, x, y + DISPLAY_HEIGHT, z, age, seed, detail, palette, fade);
        }
    }

    /**
     * The collision itself. The detector's shell hides its middle, so the flash is drawn on the camera's side of it and
     * the lightning arcs leap out of its surface; a shock ring runs out along the beam.
     */
    private static void flash(BeamBrush brush, float x, float y, float z, float[] axes, int axis, float age, long seed, Palette palette, float fade) {
        float[] glow = palette.glow();
        float[] core = palette.core();
        float tx = brush.camX() - x;
        float ty = brush.camY() - y;
        float tz = brush.camZ() - z;
        float tl = Math.max(1.0E-4F, (float) Math.sqrt(tx * tx + ty * ty + tz * tz));
        float front = Math.min(4.2F, tl * 0.5F);
        float fx = x + tx / tl * front;
        float fy = y + ty / tl * front;
        float fz = z + tz / tl * front;
        if (age < 8) {
            float k = 1 - age / 8;
            brush.dot(fx, fy, fz, 6.5F + 2.5F * (1 - k), glow[0], glow[1], glow[2], k * fade);
            brush.dot(fx, fy, fz, 3.8F * k + 0.8F, core[0], core[1], core[2], k * fade);
            brush.dot(fx, fy, fz, 1.6F * k + 0.4F, 1, 1, 1, k * fade);
        }
        if (age < 8) {
            float k = 1 - age / 8;
            float radius = 2.8F + age * 0.6F;
            ring(brush, x, y, z, axes[axis], axes[axis + 1], axes[axis + 2], radius, 0.16F, glow, 0.45F * k * fade);
        }
        if (age < 10) {
            float k = 1 - age / 10;
            long flicker = seed ^ ((long) (age / 2) * 0x9E3779B97F4A7C15L);
            for (int arc = 0; arc < 8; arc++) {
                lightning(brush, x, y, z, flicker + arc * 131L, 2.0F + rand(flicker, arc * 7 + 5) * 2.5F, glow, core, k * fade);
            }
        }
    }

    /** A jagged bolt from the shell's surface outwards, in a random direction. */
    private static void lightning(BeamBrush brush, float x, float y, float z, long seed, float reach, float[] glow, float[] core, float alpha) {
        float u = rand(seed, 1) * 2 - 1;
        float phi = rand(seed, 2) * (float) Math.PI * 2;
        float s = (float) Math.sqrt(1 - u * u);
        float dx = s * (float) Math.cos(phi);
        float dy = u;
        float dz = s * (float) Math.sin(phi);
        float shell = 2.55F / Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        int steps = 7;
        float px = x + dx * shell;
        float py = y + dy * shell;
        float pz = z + dz * shell;
        for (int k = 1; k <= steps; k++) {
            float t = shell + reach * k / steps;
            float jitter = 0.5F;
            float qx = x + dx * t + (rand(seed, k * 3 + 10) - 0.5F) * jitter * 2;
            float qy = y + dy * t + (rand(seed, k * 3 + 11) - 0.5F) * jitter * 2;
            float qz = z + dz * t + (rand(seed, k * 3 + 12) - 0.5F) * jitter * 2;
            float taper = 1 - (k - 1F) / steps * 0.7F;
            brush.ribbon(px, py, pz, qx, qy, qz, 0.28F * taper, 0.28F * taper, glow[0], glow[1], glow[2], 0.8F * alpha, 0.8F * alpha);
            brush.ribbon(px, py, pz, qx, qy, qz, 0.07F * taper, 0.07F * taper, core[0], core[1], core[2], alpha, alpha);
            px = qx;
            py = qy;
            pz = qz;
        }
    }

    /** A circle around the axis (ax, ay, az) through (x, y, z). */
    private static void ring(BeamBrush brush, float x, float y, float z, float ax, float ay, float az, float radius, float width,
                             float[] colour, float alpha) {
        float ux = Math.abs(ay) < 0.9F ? 0 : 1;
        float uy = Math.abs(ay) < 0.9F ? 1 : 0;
        float vx = ay * 0 - az * uy;
        float vy = az * ux - ax * 0;
        float vz = ax * uy - ay * ux;
        float vl = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        vx /= vl;
        vy /= vl;
        vz /= vl;
        float wx = ay * vz - az * vy;
        float wy = az * vx - ax * vz;
        float wz = ax * vy - ay * vx;
        int sides = 28;
        float px = x + vx * radius;
        float py = y + vy * radius;
        float pz = z + vz * radius;
        for (int i = 1; i <= sides; i++) {
            float a = (float) (Math.PI * 2 * i / sides);
            float c = (float) Math.cos(a) * radius;
            float s = (float) Math.sin(a) * radius;
            float qx = x + vx * c + wx * s;
            float qy = y + vy * c + wy * s;
            float qz = z + vz * c + wz * s;
            brush.ribbon(px, py, pz, qx, qy, qz, width, width, colour[0], colour[1], colour[2], alpha, alpha);
            px = qx;
            py = qy;
            pz = qz;
        }
    }

    /**
     * A hologram of the collision as particle physicists draw it: the detector's layers seen end-on, curved tracks
     * leaving the vertex (charged particles bending in the field), energy towers where they reach the calorimeter and
     * two long muon tracks. It builds up in a few ticks, holds, and fades before the next collision, a second later.
     */
    private static void eventDisplay(BeamBrush brush, float cx, float cy, float cz, float age, long seed, float detail, Palette palette, float fade) {
        float shown = displayShown(age) * fade;
        if (shown <= 0) {
            return;
        }
        float fx = cx - brush.camX();
        float fz = cz - brush.camZ();
        float fl = (float) Math.sqrt(fx * fx + fz * fz);
        float rx = fl < 1.0E-4F ? 1 : fz / fl;
        float rz = fl < 1.0E-4F ? 0 : -fx / fl;
        float[] glow = palette.glow();
        float r = DISPLAY_RADIUS;

        brush.ribbon(cx, cy - DISPLAY_HEIGHT + 2.6F, cz, cx, cy - r, cz, 0.6F, 1.8F, glow[0], glow[1], glow[2], 0.08F * shown, 0.2F * shown);
        float[] layer = {0.55F, 0.62F, 0.9F};
        circle(brush, cx, cy, cz, rx, rz, r * 0.22F, 0.02F, layer, 0.5F * shown);
        circle(brush, cx, cy, cz, rx, rz, r * 0.58F, 0.02F, layer, 0.45F * shown);
        circle(brush, cx, cy, cz, rx, rz, r * 0.8F, 0.025F, layer, 0.45F * shown);
        circle(brush, cx, cy, cz, rx, rz, r, 0.035F, glow, 0.7F * shown);

        float grow = Math.clamp(age / 4, 0, 1);
        int tracks = 5 + Math.round(9 * detail);
        for (int t = 0; t < tracks; t++) {
            float theta = rand(seed, t * 5) * (float) Math.PI * 2;
            float curve = (rand(seed, t * 5 + 1) * 2 - 1) * 1.6F / r;
            float energy = rand(seed, t * 5 + 2);
            float[] colour = TRACK_COLOURS[(int) (rand(seed, t * 5 + 3) * TRACK_COLOURS.length) % TRACK_COLOURS.length];
            float exit = track(brush, cx, cy, cz, rx, rz, theta, curve, r * 0.58F * grow, 0.035F, colour, shown);
            if (grow >= 1 && age >= 3) {
                float rin = r * 0.6F;
                float rout = rin + (0.08F + energy * 0.3F) * r;
                float bar = energy > 0.66F ? 0 : energy > 0.33F ? 1 : 2;
                float[] tower = bar == 0 ? new float[] {1.0F, 0.3F, 0.2F} : bar == 1 ? new float[] {1.0F, 0.75F, 0.2F} : new float[] {0.4F, 1.0F, 0.6F};
                float c = (float) Math.cos(exit);
                float s = (float) Math.sin(exit);
                brush.ribbon(cx + rx * c * rin, cy + s * rin, cz + rz * c * rin, cx + rx * c * rout, cy + s * rout, cz + rz * c * rout,
                        0.1F, 0.1F, tower[0], tower[1], tower[2], shown, shown);
            }
        }
        float[] muon = {1.0F, 0.25F, 0.25F};
        for (int m = 0; m < 2; m++) {
            float theta = rand(seed, 900 + m) * (float) Math.PI * 2;
            track(brush, cx, cy, cz, rx, rz, theta, (rand(seed, 910 + m) - 0.5F) * 0.15F, r * 1.05F * grow, 0.05F, muon, shown);
        }
        brush.dot(cx, cy, cz, 0.4F, 1, 1, 1, shown);
    }

    /** How much of the event display shows {@code age} ticks after its collision: it builds up, holds, then fades. */
    static float displayShown(float age) {
        return age < 2 ? age / 2 : age > 14 ? Math.max(0, (20 - age) / 6) : 1;
    }

    /** The dark screen behind each event display, drawn before the glow so the tracks read in daylight. */
    static void backdrops(BeamBrush brush, Ring ring, BeamView view, float now, @Nullable boolean[] active) {
        int cycle = cycle(view, now);
        if (cycle < 0) {
            return;
        }
        float shown = displayShown(collisionAge(view, now, cycle));
        for (int d = 0; d < ring.detectorCount(); d++) {
            if (active != null && (d >= active.length || !active[d])) {
                continue;
            }
            float x = ring.detectors()[d * 3];
            float y = ring.detectors()[d * 3 + 1] + DISPLAY_HEIGHT;
            float z = ring.detectors()[d * 3 + 2];
            float fade = fade(brush.distance(x, y, z), DETECTOR_FADE_START, DETECTOR_FADE_END);
            brush.disc(x, y, z, DISPLAY_RADIUS * 1.12F, 0.02F, 0.02F, 0.06F, 0.62F * shown * fade * fade);
        }
    }

    /** A track from the display's centre: heading {@code theta}, bending by {@code curve} per block; returns its final heading. */
    private static float track(BeamBrush brush, float cx, float cy, float cz, float rx, float rz, float theta, float curve, float length,
                               float width, float[] colour, float alpha) {
        if (length <= 0.01F) {
            return theta;
        }
        int steps = 9;
        float px = 0;
        float py = 0;
        float heading = theta;
        for (int k = 1; k <= steps; k++) {
            float ds = length / steps;
            float mid = heading + curve * ds / 2;
            float qx = px + (float) Math.cos(mid) * ds;
            float qy = py + (float) Math.sin(mid) * ds;
            heading += curve * ds;
            float a0 = alpha * (0.55F + 0.45F * (k - 1F) / steps);
            float a1 = alpha * (0.55F + 0.45F * (float) k / steps);
            brush.ribbon(cx + rx * px, cy + py, cz + rz * px, cx + rx * qx, cy + qy, cz + rz * qx, width, width,
                    colour[0], colour[1], colour[2], a0, a1);
            px = qx;
            py = qy;
        }
        return (float) Math.atan2(py, px);
    }

    private static void circle(BeamBrush brush, float cx, float cy, float cz, float rx, float rz, float radius, float width, float[] colour, float alpha) {
        int sides = 32;
        float px = radius;
        float py = 0;
        for (int i = 1; i <= sides; i++) {
            float a = (float) (Math.PI * 2 * i / sides);
            float qx = (float) Math.cos(a) * radius;
            float qy = (float) Math.sin(a) * radius;
            brush.ribbon(cx + rx * px, cy + py, cz + rz * px, cx + rx * qx, cy + qy, cz + rz * qx, width, width,
                    colour[0], colour[1], colour[2], alpha, alpha);
            px = qx;
            py = qy;
        }
    }

    // ---- beam loss -------------------------------------------------------------------------------------------------

    /** The flare shooting out of the ring to where the lost beam ended, the hit flash, then the ring dull red while it cools down. */
    private static void loss(BeamBrush brush, Ring ring, BeamView view, float now) {
        float age = now - view.since();
        float cool = Math.clamp(1 - age / InjectorBlockEntity.COOLDOWN_TICKS, 0, 1);
        float flicker = age < 20 ? 0.6F + 0.4F * (float) Math.abs(Math.sin(age * 2.7F)) : 0.45F + 0.12F * (float) Math.sin(now * 0.12F);
        float surge = age < 8 ? 1 - age / 8 : 0;
        float[] dull = {0.9F, 0.15F, 0.05F};
        int count = ring.nodeCount();
        float[] n = ring.nodes();
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            float f = fade(brush.distance(n[i * 3], n[i * 3 + 1], n[i * 3 + 2]), BEAM_FADE_START, BEAM_FADE_END);
            brush.ribbon(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], n[j * 3], n[j * 3 + 1], n[j * 3 + 2], 0.16F, 0.16F,
                    dull[0], dull[1], dull[2], 0.55F * flicker * cool * f, 0.55F * flicker * cool * f);
            if (surge > 0) {
                brush.ribbon(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], n[j * 3], n[j * 3 + 1], n[j * 3 + 2], 0.7F, 0.7F,
                        LOSS_GLOW[0], LOSS_GLOW[1], LOSS_GLOW[2], 0.6F * surge * f, 0.6F * surge * f);
                brush.ribbon(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], n[j * 3], n[j * 3 + 1], n[j * 3 + 2], 0.12F, 0.12F,
                        LOSS_CORE[0], LOSS_CORE[1], LOSS_CORE[2], surge * f, surge * f);
                brush.dot(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], 1.6F * surge, LOSS_GLOW[0], LOSS_GLOW[1], LOSS_GLOW[2], 0.8F * surge * f);
            }
        }
        if (view.lossFrom() == null || view.lossEnd() == null || age >= FLARE_TICKS) {
            return;
        }
        float[] from = new float[3];
        float[] end = new float[3];
        lossLine(view, ring, from, end);
        float reach = Math.min(1, age / 3);
        float tx = from[0] + (end[0] - from[0]) * reach;
        float ty = from[1] + (end[1] - from[1]) * reach;
        float tz = from[2] + (end[2] - from[2]) * reach;
        float k = 1 - age / FLARE_TICKS;
        float pulse = 1 + 0.35F * (float) Math.sin(age * 2.1F);
        brush.ribbon(from[0], from[1], from[2], tx, ty, tz, 1.8F * pulse * k + 0.2F, 1.4F * pulse * k + 0.2F,
                LOSS_GLOW[0], LOSS_GLOW[1], LOSS_GLOW[2], 0.5F * k, 0.5F * k);
        brush.ribbon(from[0], from[1], from[2], tx, ty, tz, 0.55F * pulse, 0.45F * pulse,
                LOSS_GLOW[0], LOSS_GLOW[1], LOSS_GLOW[2], k, k);
        brush.ribbon(from[0], from[1], from[2], tx, ty, tz, 0.16F, 0.12F, LOSS_CORE[0], LOSS_CORE[1], LOSS_CORE[2], k, k);
        brush.dot(from[0], from[1], from[2], 3.5F * k + 0.6F, LOSS_GLOW[0], LOSS_GLOW[1], LOSS_GLOW[2], 0.9F * k);
        brush.dot(from[0], from[1], from[2], 1.2F * k + 0.2F, LOSS_CORE[0], LOSS_CORE[1], LOSS_CORE[2], k);
        if (reach >= 1 && view.lossHit() && age < 14) {
            float h = 1 - (age - 3) / 11;
            brush.dot(end[0], end[1], end[2], 4.5F * h + 0.6F, LOSS_GLOW[0], LOSS_GLOW[1], LOSS_GLOW[2], 0.9F * h);
            brush.dot(end[0], end[1], end[2], 1.4F * h + 0.2F, LOSS_CORE[0], LOSS_CORE[1], LOSS_CORE[2], h);
        }
    }

    // ---- dark strokes ----------------------------------------------------------------------------------------------

    /** Whether {@link #soot} draws anything now, so the dark buffer is only asked for when needed. */
    static boolean needsSoot(BeamView view, float now) {
        return switch (view.run()) {
            case SPIN_UP, COLLIDING, DUMP -> palette(view.detector()).darkCore() && energy(view, now) > 0.6F;
            case BEAM_LOSS -> view.lossFrom() != null && view.lossEnd() != null && now - view.since() < SOOT_TICKS;
            default -> false;
        };
    }

    /** Drawn after the glow: the stage 11 beam's black core, and a lost beam's scorched trail fading away. */
    static void soot(BeamBrush brush, Ring ring, BeamView view, float now) {
        if (view.run() == RunState.BEAM_LOSS) {
            float age = now - view.since();
            if (view.lossFrom() == null || view.lossEnd() == null || age >= SOOT_TICKS || age < 2) {
                return;
            }
            float[] from = new float[3];
            float[] end = new float[3];
            lossLine(view, ring, from, end);
            float k = 1 - age / SOOT_TICKS;
            brush.ribbon(from[0], from[1], from[2], end[0], end[1], end[2], 0.22F, 0.16F, 0.06F, 0.04F, 0.03F, 0.85F * k, 0.7F * k);
            return;
        }
        float dark = Math.clamp((energy(view, now) - 0.6F) / 0.4F, 0, 1);
        int count = ring.nodeCount();
        float[] n = ring.nodes();
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            float f = fade(brush.distance(n[i * 3], n[i * 3 + 1], n[i * 3 + 2]), BEAM_FADE_START, BEAM_FADE_END);
            brush.ribbon(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], n[j * 3], n[j * 3 + 1], n[j * 3 + 2], 0.1F, 0.1F,
                    0.0F, 0.0F, 0.02F, 0.97F * dark * f, 0.97F * dark * f);
        }
    }

    private static void lossLine(BeamView view, Ring ring, float[] from, float[] end) {
        BlockPos origin = ring.origin();
        from[0] = view.lossFrom().getX() + 0.5F;
        from[1] = view.lossFrom().getY() + 0.5F;
        from[2] = view.lossFrom().getZ() + 0.5F;
        end[0] = view.lossEnd().getX() + 0.5F;
        end[1] = view.lossEnd().getY() + 0.5F;
        end[2] = view.lossEnd().getZ() + 0.5F;
        from[0] -= origin.getX();
        from[1] -= origin.getY();
        from[2] -= origin.getZ();
        end[0] -= origin.getX();
        end[1] -= origin.getY();
        end[2] -= origin.getZ();
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------

    private static float[] mix(float[] a, float[] b, float t) {
        return new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    static long seed(float x, float y, float z, int cycle) {
        long h = Float.floatToIntBits(x) * 0x9E3779B97F4A7C15L;
        h ^= Float.floatToIntBits(y) * 0xC2B2AE3D27D4EB4FL;
        h ^= Float.floatToIntBits(z) * 0x165667B19E3779F9L;
        return h ^ cycle * 0x27D4EB2F165667C5L;
    }

    /** A repeatable random number in [0, 1) for {@code seed} and {@code index}. */
    static float rand(long seed, int index) {
        long z = seed + index * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (z >>> 40) / (float) (1L << 24);
    }
}
