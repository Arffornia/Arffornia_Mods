package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.machine.LineOfSight;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStat;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStats;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The ring rules of the Particle Accelerator (spec 022). A segment is checked once, when it is linked or when a block
 * on its line changes ({@link #checkSegment}, at most {@link #MAX_SEGMENT} block reads); the whole ring is then judged
 * from those cached checks without reading the world ({@link #evaluate}). Positions in unloaded chunks are never
 * read: they make a segment unknown, never missing (research rule R3).
 */
public final class RingValidator {
    public static final int MIN_SEGMENT = 4;
    public static final int MAX_SEGMENT = 24;
    public static final int LEVEL_TOLERANCE = 2;
    public static final int MIN_PYLONS = 4;
    public static final int MAX_PYLONS = 64;
    public static final int MIN_LENGTH = 48;
    /** The ring's nodes fit in 128 x 128 blocks, 8 x 8 chunks (D3). */
    public static final int MAX_SPAN = 128;
    public static final int MAX_BOOSTERS = 16;
    public static final int MAX_DETECTORS = 12;
    public static final int BLOCKS_PER_DETECTOR = 40;
    /** The beam may bend at the Injector like at a Mk1 pylon. */
    public static final int INJECTOR_MAX_BEND = 45;
    private static final double ANGLE_EPSILON = 0.01;

    public enum Problem {
        NOT_CLOSED, TOO_SHORT, TOO_LONG, BLOCKED, UNLOADED, NOT_LEVEL, BEND_TOO_SHARP, TOO_FEW_PYLONS, TOO_MANY_PYLONS,
        RING_TOO_SHORT, TOO_WIDE, TOO_MANY_BOOSTERS, TOO_MANY_DETECTORS, DETECTORS_SHARE_SEGMENT, IN_ANOTHER_RING,
        ALREADY_IN_RING, NOT_YOURS, INJECTOR_UNLOADED;

        public String translationKey() {
            return "chat.arffornia.accelerator.problem." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** One broken rule, where it is broken, and the measured value against its limit when there is one. */
    public record Issue(Problem problem, BlockPos at, double value, double limit) {
        public static Issue at(Problem problem, BlockPos at) {
            return new Issue(problem, at, 0, 0);
        }

        public Component describe() {
            return Component.translatable(problem.translationKey(), at.getX(), at.getY(), at.getZ(),
                    Math.round(value), Math.round(limit));
        }
    }

    /**
     * One segment's check: its problem, if any, the detectors its line passes through, its length and the blocks read.
     */
    public record SegmentCheck(@Nullable Issue issue, double length, List<BlockPos> detectors, int reads) {
        public boolean valid() {
            return issue == null;
        }
    }

    /** One node of the ring after the Injector: a pylon head, its tier and role. */
    public record Pylon(BlockPos pos, int maxBend, PylonRole role, int boost) {
    }

    /** A segment from node {@code i} to node {@code i + 1}: whether it is linked and its last check. */
    public record Segment(boolean linked, @Nullable SegmentCheck check) {
    }

    /**
     * The validated ring: closed means every segment is linked; valid means no rule is broken. {@code bendLoss} is the
     * sum of the bends in units of 45 degrees.
     */
    public record RingState(boolean closed, boolean valid, double length, int pylons, int bends, int boosters, int boostLevels,
                            int focus, int coolers, List<BlockPos> detectors, double energyCeiling, List<Issue> issues) {
        public static final RingState EMPTY = new RingState(false, false, 0, 0, 0, 0, 0, 0, 0, List.of(), 0, List.of());
    }

    private RingValidator() {
    }

    public static double length(BlockPos from, BlockPos to) {
        return Math.sqrt(from.distSqr(to));
    }

    /** {@link #checkSegment(BlockGetter, Predicate, BlockPos, BlockPos, BlockPos)} on the loaded chunks of {@code level}. */
    public static SegmentCheck checkSegment(ServerLevel level, BlockPos injector, BlockPos from, BlockPos to) {
        LoadedChunks chunks = new LoadedChunks(level);
        return checkSegment(chunks, chunks::isLoaded, injector, from, to);
    }

    /**
     * Checks the segment from {@code from} to {@code to}: its length, then a clear line between them. Air, blocks
     * without collision, this Injector's own blocks and formed detectors of the Injector's team let the beam through;
     * another team's detector blocks it (decision D9).
     */
    public static SegmentCheck checkSegment(BlockGetter level, Predicate<BlockPos> loaded, BlockPos injector, BlockPos from, BlockPos to) {
        double length = length(from, to);
        if (length < MIN_SEGMENT) {
            return new SegmentCheck(new Issue(Problem.TOO_SHORT, from, length, MIN_SEGMENT), length, List.of(), 0);
        }
        if (length > MAX_SEGMENT) {
            return new SegmentCheck(new Issue(Problem.TOO_LONG, from, length, MAX_SEGMENT), length, List.of(), 0);
        }
        List<BlockPos> detectors = new ArrayList<>(1);
        LineOfSight.Walk walk = LineOfSight.walk(from, to, loaded, cell -> passes(level, injector, cell, detectors));
        return switch (walk.stop()) {
            case CLEAR -> new SegmentCheck(null, length, List.copyOf(detectors), walk.reads());
            case UNLOADED -> new SegmentCheck(Issue.at(Problem.UNLOADED, walk.at()), length, List.of(), walk.reads());
            case BLOCKED -> new SegmentCheck(Issue.at(Problem.BLOCKED, walk.at()), length, List.of(), walk.reads());
        };
    }

    private static boolean passes(BlockGetter level, BlockPos injector, BlockPos cell, List<BlockPos> detectors) {
        BlockState state = level.getBlockState(cell);
        if (state.isAir() || state.getCollisionShape(level, cell).isEmpty()) {
            return true;
        }
        if (!state.hasBlockEntity()) {
            return false;
        }
        if (level.getBlockEntity(cell) instanceof DetectorBlockEntity detector && detector.isFormed()
                && level.getBlockEntity(injector) instanceof InjectorBlockEntity owner && detector.linkedProgressionId() == owner.linkedProgressionId()) {
            detectors.add(cell.immutable());
            return true;
        }
        return level.getBlockEntity(cell) instanceof MultiblockPartBlockEntity part && part.belongsTo(injector);
    }

    /** The angle, in degrees, the beam turns by at {@code node} on its way from {@code previous} to {@code next}. */
    public static double bend(BlockPos previous, BlockPos node, BlockPos next) {
        double ax = node.getX() - previous.getX(), ay = node.getY() - previous.getY(), az = node.getZ() - previous.getZ();
        double bx = next.getX() - node.getX(), by = next.getY() - node.getY(), bz = next.getZ() - node.getZ();
        double norms = Math.sqrt(ax * ax + ay * ay + az * az) * Math.sqrt(bx * bx + by * by + bz * bz);
        if (norms == 0) {
            return 180;
        }
        return Math.toDegrees(Math.acos(Math.clamp((ax * bx + ay * by + az * bz) / norms, -1.0, 1.0)));
    }

    public static boolean bendAllowed(double angle, int maxBend) {
        return angle <= maxBend + ANGLE_EPSILON;
    }

    @Nullable
    public static Issue levelIssue(BlockPos injector, BlockPos pylon) {
        int offset = Math.abs(pylon.getY() - injector.getY());
        return offset > LEVEL_TOLERANCE ? new Issue(Problem.NOT_LEVEL, pylon, offset, LEVEL_TOLERANCE) : null;
    }

    /** The span of the ring's nodes along x or z, whichever is wider, in blocks. */
    public static int span(BlockPos injector, List<BlockPos> pylons) {
        int minX = injector.getX(), maxX = minX, minZ = injector.getZ(), maxZ = minZ;
        for (BlockPos pos : pylons) {
            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        return Math.max(maxX - minX, maxZ - minZ) + 1;
    }

    /** How many detectors a ring of {@code length} blocks may hold (D4, D13). */
    public static int detectorAllowance(double length) {
        return Math.min(MAX_DETECTORS, (int) Math.floor(length / BLOCKS_PER_DETECTOR));
    }

    /**
     * Judges the whole ring from its cached segment checks; reads nothing from the world. Node 0 is the Injector at
     * {@code injector}; node {@code i > 0} is {@code pylons[i - 1]}; segment {@code i} runs from node {@code i} to node
     * {@code i + 1}, the last one back to the Injector.
     */
    public static RingState evaluate(BlockPos injector, List<Pylon> pylons, List<Segment> segments, MachineStats stats) {
        if (pylons.isEmpty()) {
            return new RingState(false, false, 0, 0, 0, 0, 0, 0, 0, List.of(), 0,
                    List.of(new Issue(Problem.TOO_FEW_PYLONS, injector, 0, MIN_PYLONS)));
        }
        List<Issue> issues = new ArrayList<>();
        int nodes = pylons.size() + 1;
        boolean closed = true;
        double length = 0;
        List<BlockPos> detectors = new ArrayList<>();
        for (int i = 0; i < nodes; i++) {
            Segment segment = segments.get(i);
            BlockPos from = node(injector, pylons, i);
            if (!segment.linked()) {
                closed = false;
                issues.add(Issue.at(Problem.NOT_CLOSED, from));
                continue;
            }
            SegmentCheck check = segment.check();
            if (check == null) {
                issues.add(Issue.at(Problem.UNLOADED, from));
                continue;
            }
            length += check.length();
            if (check.issue() != null) {
                issues.add(check.issue());
            }
            if (check.detectors().size() > 1) {
                issues.add(Issue.at(Problem.DETECTORS_SHARE_SEGMENT, check.detectors().get(1)));
            }
            detectors.addAll(check.detectors());
        }
        int bends = 0;
        double bendUnits = 0;
        for (int i = 0; i < nodes; i++) {
            if (!segments.get(i).linked() || !segments.get(Math.floorMod(i - 1, nodes)).linked()) {
                continue;
            }
            BlockPos at = node(injector, pylons, i);
            double angle = bend(node(injector, pylons, i - 1), at, node(injector, pylons, i + 1));
            int maxBend = i == 0 ? INJECTOR_MAX_BEND : pylons.get(i - 1).maxBend();
            if (angle > ANGLE_EPSILON) {
                bends++;
                bendUnits += angle / 45.0;
            }
            if (!bendAllowed(angle, maxBend)) {
                issues.add(new Issue(Problem.BEND_TOO_SHARP, at, angle, maxBend));
            }
        }
        int boosters = 0, boostLevels = 0, focus = 0, coolers = 0;
        for (Pylon pylon : pylons) {
            Issue level = levelIssue(injector, pylon.pos());
            if (level != null) {
                issues.add(level);
            }
            switch (pylon.role()) {
                case BOOSTER -> {
                    boosters++;
                    boostLevels += pylon.boost();
                }
                case FOCUS -> focus++;
                case COOLER -> coolers++;
                case GUIDE -> {
                }
            }
        }
        if (pylons.size() < MIN_PYLONS) {
            issues.add(new Issue(Problem.TOO_FEW_PYLONS, injector, pylons.size(), MIN_PYLONS));
        }
        if (pylons.size() > MAX_PYLONS) {
            issues.add(new Issue(Problem.TOO_MANY_PYLONS, injector, pylons.size(), MAX_PYLONS));
        }
        if (closed && length < MIN_LENGTH) {
            issues.add(new Issue(Problem.RING_TOO_SHORT, injector, length, MIN_LENGTH));
        }
        int span = span(injector, pylons.stream().map(Pylon::pos).toList());
        if (span > MAX_SPAN) {
            issues.add(new Issue(Problem.TOO_WIDE, injector, span, MAX_SPAN));
        }
        if (boosters > MAX_BOOSTERS) {
            issues.add(new Issue(Problem.TOO_MANY_BOOSTERS, injector, boosters, MAX_BOOSTERS));
        }
        int allowance = detectorAllowance(length);
        if (detectors.size() > allowance) {
            issues.add(new Issue(Problem.TOO_MANY_DETECTORS, detectors.get(allowance), detectors.size(), allowance));
        }
        double ceiling = energyCeiling(stats, boostLevels, length, bendUnits);
        return new RingState(closed, closed && issues.isEmpty(), length, pylons.size(), bends, boosters, boostLevels, focus, coolers,
                List.copyOf(detectors), ceiling, List.copyOf(issues));
    }

    /**
     * {@code E_max = boost levels x booster_gain x min(1, L / L_ref) - bends x bend_loss}, clamped to {@code [0, E_cap]};
     * a bend counts once per 45 degrees, so tight bends cost more.
     */
    public static double energyCeiling(MachineStats stats, int boostLevels, double length, double bendUnits) {
        double reference = Math.max(1, stats.get(MachineStat.RING_REFERENCE_LENGTH));
        double gained = boostLevels * stats.get(MachineStat.BOOSTER_GAIN) * Math.min(1, length / reference);
        double ceiling = gained - bendUnits * stats.get(MachineStat.BEND_LOSS);
        return Math.clamp(ceiling, 0, stats.get(MachineStat.ENERGY_CAP));
    }

    static BlockPos node(BlockPos injector, List<Pylon> pylons, int index) {
        int i = Math.floorMod(index, pylons.size() + 1);
        return i == 0 ? injector : pylons.get(i - 1).pos();
    }
}
