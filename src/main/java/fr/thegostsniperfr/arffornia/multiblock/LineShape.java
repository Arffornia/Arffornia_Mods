package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * A straight tunnel: the trigger (entry) at one end, then a line of identical 3x3 slices running away from its front,
 * then an exit block. Every slice is a ring of casing around an open centre the items ride through; window blocks may
 * replace casing in a segment ring. The entry and exit sit in the centre of end rings of casing, which carry the ports.
 * In a definition file:
 * <pre>{@code
 * "shape": { "type": "arffornia:line", "casing": ["arffornia:tunnel_kiln_casing"], "windows": ["minecraft:glass"],
 *            "exit": "arffornia:tunnel_kiln_exit", "segments": { "min": 3, "max": 24 },
 *            "entry_ports": { "item_input": { "min": 1, "max": 1 } }, "exit_ports": { "item_output": { "min": 1, "max": 1 } } }
 * }</pre>
 * Checking it reads at most {@code (max + 2) x 9} blocks.
 */
public record LineShape(List<Block> casing, List<Block> windows, Block exit, CuboidShape.Range segments,
                        Map<PortKind, CuboidShape.Range> entryPorts, Map<PortKind, CuboidShape.Range> exitPorts) implements MultiblockShape {
    private static final int MAX_SEGMENTS = 64;

    /** Why a tunnel does not form; {@link #message} names the machine. */
    public record Problem(Kind kind, List<Object> args) {
        public enum Kind { NO_EXIT, TOO_SHORT, TOO_LONG, INCOMPLETE, PORT_COUNT }

        Component message(Component machine) {
            List<Object> all = new ArrayList<>();
            all.add(machine);
            all.addAll(args);
            return Component.translatable("chat.arffornia.multiblock.line." + kind.name().toLowerCase(Locale.ROOT), all.toArray());
        }
    }

    public record Evaluation(Optional<Formation> formation, Optional<Problem> problem) {
        static Evaluation failed(Problem.Kind kind, Object... args) {
            return new Evaluation(Optional.empty(), Optional.of(new Problem(kind, List.of(args))));
        }
    }

    private static final Codec<Map<PortKind, CuboidShape.Range>> PORTS_CODEC = Codec.unboundedMap(PortKind.CODEC, CuboidShape.Range.CODEC);
    private static final StreamCodec<ByteBuf, Map<PortKind, CuboidShape.Range>> PORTS_STREAM_CODEC =
            ByteBufCodecs.map(HashMap::new, PortKind.STREAM_CODEC, CuboidShape.Range.STREAM_CODEC);

    public static final MapCodec<LineShape> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BuiltInRegistries.BLOCK.byNameCodec().listOf(1, 16).fieldOf("casing").forGetter(LineShape::casing),
            BuiltInRegistries.BLOCK.byNameCodec().listOf(0, 16).optionalFieldOf("windows", List.of()).forGetter(LineShape::windows),
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("exit").forGetter(LineShape::exit),
            CuboidShape.Range.CODEC.fieldOf("segments").forGetter(LineShape::segments),
            PORTS_CODEC.optionalFieldOf("entry_ports", Map.of()).forGetter(LineShape::entryPorts),
            PORTS_CODEC.optionalFieldOf("exit_ports", Map.of()).forGetter(LineShape::exitPorts)
    ).apply(instance, LineShape::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, LineShape> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.BLOCK).apply(ByteBufCodecs.list(16)), LineShape::casing,
            ByteBufCodecs.registry(Registries.BLOCK).apply(ByteBufCodecs.list(16)), LineShape::windows,
            ByteBufCodecs.registry(Registries.BLOCK), LineShape::exit,
            CuboidShape.Range.STREAM_CODEC, LineShape::segments,
            PORTS_STREAM_CODEC, LineShape::entryPorts,
            PORTS_STREAM_CODEC, LineShape::exitPorts,
            LineShape::new);

    public LineShape {
        casing = List.copyOf(casing);
        windows = List.copyOf(windows);
        entryPorts = Map.copyOf(entryPorts);
        exitPorts = Map.copyOf(exitPorts);
        if (casing.isEmpty()) {
            throw new IllegalArgumentException("a tunnel needs a casing block");
        }
        if (segments.min() < 1 || segments.min() > segments.max() || segments.max() > MAX_SEGMENTS) {
            throw new IllegalArgumentException("segments need 1 <= min <= max <= " + MAX_SEGMENTS + "; got " + segments.min() + " to " + segments.max());
        }
    }

    @Override
    public Optional<Formation> match(BlockGetter level, BlockPos trigger) {
        return evaluate(level, trigger).formation();
    }

    @Override
    public Optional<Component> problem(BlockGetter level, BlockPos trigger, Component machine) {
        return evaluate(level, trigger).problem().map(problem -> problem.message(machine));
    }

    @Override
    public PartChoice choice(BlockState expected, int aboveTrigger) {
        if (expected.getBlock() instanceof PortBlock port) {
            CuboidShape.Range count = entryPorts.getOrDefault(port.kind(), exitPorts.getOrDefault(port.kind(), new CuboidShape.Range(0, 0)));
            return PartChoice.port(Component.translatable("gui.arffornia.plan.port_at_end"), count);
        }
        return casing.contains(expected.getBlock()) && !windows.isEmpty()
                ? PartChoice.windows("gui.arffornia.plan.window_in_segment", windows) : PartChoice.FIXED;
    }

    @Override
    public Optional<Component> sizes() {
        return Optional.of(Component.translatable("gui.arffornia.plan.sizes.line", segments.min(), segments.max()));
    }

    /** The direction the tunnel runs from its entry: away from the entry's front. */
    static Direction along(BlockGetter level, BlockPos trigger) {
        BlockState state = level.getBlockState(trigger);
        return state.hasProperty(ControllerBlock.FACING) ? state.getValue(ControllerBlock.FACING).getOpposite() : Direction.SOUTH;
    }

    /** The eight ring positions around the centre of the slice at {@code centre}, for a tunnel running {@code along}. */
    static List<BlockPos> ring(BlockPos centre, Direction along) {
        Direction side = along.getClockWise();
        List<BlockPos> ring = new ArrayList<>(8);
        for (int up = -1; up <= 1; up++) {
            for (int across = -1; across <= 1; across++) {
                if (up != 0 || across != 0) {
                    ring.add(centre.relative(side, across).above(up));
                }
            }
        }
        return ring;
    }

    public Evaluation evaluate(BlockGetter level, BlockPos trigger) {
        Direction along = along(level, trigger);
        int length = -1;
        for (int step = 1; step <= segments.max() + 1; step++) {
            if (level.getBlockState(trigger.relative(along, step)).is(exit)) {
                length = step - 1;
                break;
            }
        }
        if (length < 0) {
            return hasExitBeyond(level, trigger, along)
                    ? Evaluation.failed(Problem.Kind.TOO_LONG, segments.max())
                    : Evaluation.failed(Problem.Kind.NO_EXIT);
        }
        if (length < segments.min()) {
            return Evaluation.failed(Problem.Kind.TOO_SHORT, length, segments.min());
        }
        List<BlockPos> positions = new ArrayList<>();
        positions.add(trigger.immutable());
        int wrong = 0;
        Map<PortKind, Integer> entryCounts = new EnumMap<>(PortKind.class);
        Map<PortKind, Integer> exitCounts = new EnumMap<>(PortKind.class);
        for (int step = 0; step <= length + 1; step++) {
            BlockPos centre = trigger.relative(along, step);
            boolean end = step == 0 || step == length + 1;
            if (step == length + 1) {
                positions.add(centre.immutable());
            } else if (step > 0 && !level.getBlockState(centre).isAir()) {
                wrong++;
            }
            for (BlockPos pos : ring(centre, along)) {
                BlockState state = level.getBlockState(pos);
                if (end && state.getBlock() instanceof PortBlock port) {
                    (step == 0 ? entryCounts : exitCounts).merge(port.kind(), 1, Integer::sum);
                    positions.add(pos.immutable());
                } else if (casing.contains(state.getBlock()) || !end && windows.contains(state.getBlock())) {
                    positions.add(pos.immutable());
                } else {
                    wrong++;
                }
            }
        }
        if (wrong > 0) {
            return Evaluation.failed(Problem.Kind.INCOMPLETE, wrong);
        }
        for (boolean entry : new boolean[] {true, false}) {
            Map<PortKind, CuboidShape.Range> rules = entry ? entryPorts : exitPorts;
            Map<PortKind, Integer> counts = entry ? entryCounts : exitCounts;
            for (PortKind kind : PortKind.values()) {
                CuboidShape.Range range = rules.getOrDefault(kind, new CuboidShape.Range(0, 0));
                int count = counts.getOrDefault(kind, 0);
                if (!range.contains(count)) {
                    return Evaluation.failed(Problem.Kind.PORT_COUNT, range.min(), range.max(), PortBlock.of(kind).getName(), count);
                }
            }
        }
        Direction front = along.getOpposite();
        return new Evaluation(Optional.of(new Formation(trigger, front, false, positions, length)), Optional.empty());
    }

    private boolean hasExitBeyond(BlockGetter level, BlockPos trigger, Direction along) {
        for (int step = segments.max() + 2; step <= MAX_SEGMENTS + 1; step++) {
            if (level.getBlockState(trigger.relative(along, step)).is(exit)) {
                return true;
            }
        }
        return false;
    }

    /**
     * What a tunnel through the exit already placed still lacks, or the shortest tunnel when there is no exit yet:
     * casing for every wrong ring block, air for a blocked centre, the exit, and the ports each end still needs.
     */
    @Override
    public List<BlockPlacement> missing(BlockGetter level, BlockPos trigger, Direction preferredFacing) {
        Direction along = along(level, trigger);
        int length = segments.min();
        for (int step = 1; step <= segments.max() + 1; step++) {
            if (level.getBlockState(trigger.relative(along, step)).is(exit)) {
                length = Math.max(step - 1, segments.min());
                break;
            }
        }
        List<BlockPlacement> missing = new ArrayList<>();
        BlockState casingState = casing.getFirst().defaultBlockState();
        for (int step = 0; step <= length + 1; step++) {
            BlockPos centre = trigger.relative(along, step);
            boolean end = step == 0 || step == length + 1;
            if (step == length + 1 && !level.getBlockState(centre).is(exit)) {
                missing.add(new BlockPlacement(centre.immutable(), exit.defaultBlockState()));
            } else if (step > 0 && step <= length && !level.getBlockState(centre).isAir()) {
                missing.add(new BlockPlacement(centre.immutable(), Blocks.AIR.defaultBlockState()));
            }
            Map<PortKind, CuboidShape.Range> rules = step == 0 ? entryPorts : exitPorts;
            Map<PortKind, Integer> counts = new EnumMap<>(PortKind.class);
            List<Integer> spots = new ArrayList<>();
            for (BlockPos pos : ring(centre, along)) {
                BlockState state = level.getBlockState(pos);
                if (end && state.getBlock() instanceof PortBlock port) {
                    counts.merge(port.kind(), 1, Integer::sum);
                } else if (!(casing.contains(state.getBlock()) || !end && windows.contains(state.getBlock()))) {
                    if (end) {
                        spots.add(missing.size());
                    }
                    missing.add(new BlockPlacement(pos.immutable(), casingState));
                }
            }
            if (!end) {
                continue;
            }
            // The sides of the ring first: a port in a lower corner is hard to reach.
            spots.sort(Comparator.comparingInt(index -> Math.abs(missing.get(index).pos().getY() - centre.getY())));
            int spot = 0;
            for (PortKind kind : PortKind.values()) {
                int needed = rules.getOrDefault(kind, new CuboidShape.Range(0, 0)).min() - counts.getOrDefault(kind, 0);
                for (; needed > 0 && spot < spots.size(); needed--, spot++) {
                    int index = spots.get(spot);
                    missing.set(index, new BlockPlacement(missing.get(index).pos(), PortBlock.of(kind, step == 0 ? along.getOpposite() : along)));
                }
            }
        }
        return missing;
    }
}
