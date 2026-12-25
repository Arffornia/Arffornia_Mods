package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.multiblock.CuboidShape.Range;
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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Several copies of one fixed unit joined to a hub by link blocks: the Alloy Furnace is two to four Smelter kilns whose
 * fronts open onto molten-metal channels that run, level, to its crucible. The trigger is the hub. Links are found by
 * walking link blocks connected to it horizontally; a unit counts when its own trigger block touches a link (or the
 * hub) from the side, and the whole unit then has to match its template in any orientation. In a definition file:
 * <pre>{@code
 * "shape": { "type": "arffornia:linked_units",
 *            "unit": { "layers": [["CCC", "CCC", "CCC"], ["BKB", "O#I", "BEB"], ["BBB", "BBB", "BBB"]],
 *                      "key": { "C": "arffornia:machine_casing", "K": "arffornia:smelter_controller", ... } },
 *            "unit_trigger": "arffornia:smelter_controller", "link": ["arffornia:molten_channel"],
 *            "units": { "min": 2, "max": 4 }, "planned_units": 3, "max_links": 16 }
 * }</pre>
 * Unit layers go bottom to top; in a layer, rows go from the front (north) to the back and characters from west to
 * east; a space is not part of the unit.
 */
public final class LinkedUnitsShape implements MultiblockShape {
    /** A unit as readable layers and a key from one character to a block. */
    public record Pattern(List<List<String>> layers, Map<String, Block> key) {
        static final Codec<Pattern> CODEC = RecordCodecBuilder.<Pattern>create(instance -> instance.group(
                Codec.STRING.listOf().listOf().fieldOf("layers").forGetter(Pattern::layers),
                Codec.unboundedMap(Codec.STRING, BuiltInRegistries.BLOCK.byNameCodec()).fieldOf("key").forGetter(Pattern::key)
        ).apply(instance, Pattern::new)).validate(Pattern::validate);
        static final StreamCodec<RegistryFriendlyByteBuf, Pattern> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).apply(ByteBufCodecs.list()), Pattern::layers,
                ByteBufCodecs.<RegistryFriendlyByteBuf, String, Block, Map<String, Block>>map(HashMap::new, ByteBufCodecs.STRING_UTF8,
                        ByteBufCodecs.registry(Registries.BLOCK)), Pattern::key,
                Pattern::new);

        public Pattern {
            layers = layers.stream().map(List::copyOf).toList();
            key = Map.copyOf(key);
        }

        private DataResult<Pattern> validate() {
            for (List<String> layer : layers) {
                for (String row : layer) {
                    for (char c : row.toCharArray()) {
                        if (c != ' ' && !key.containsKey(String.valueOf(c))) {
                            return DataResult.error(() -> "unit layer uses '" + c + "', which the key does not define");
                        }
                    }
                }
            }
            return DataResult.success(this);
        }

        List<BlockPlacement> blocks() {
            List<BlockPlacement> blocks = new ArrayList<>();
            for (int y = 0; y < layers.size(); y++) {
                for (int z = 0; z < layers.get(y).size(); z++) {
                    String row = layers.get(y).get(z);
                    for (int x = 0; x < row.length(); x++) {
                        char c = row.charAt(x);
                        if (c != ' ') {
                            blocks.add(new BlockPlacement(new BlockPos(x, y, z), key.get(String.valueOf(c)).defaultBlockState()));
                        }
                    }
                }
            }
            return blocks;
        }
    }

    /** Why a structure does not form; {@link #message} names the machine. */
    public record Problem(Kind kind, List<Object> args) {
        public enum Kind { NO_LINK, TOO_MANY_LINKS, SHARED_LINK, UNIT_COUNT, UNIT_INCOMPLETE }

        Component message(Component machine) {
            List<Object> all = new ArrayList<>();
            all.add(machine);
            all.addAll(args);
            return Component.translatable("chat.arffornia.multiblock." + kind.name().toLowerCase(Locale.ROOT), all.toArray());
        }
    }

    /** The result of checking the blocks around a hub: a formation, or the first problem found. */
    public record Evaluation(Optional<Formation> formation, Optional<Problem> problem) {
        static Evaluation failed(Problem.Kind kind, Object... args) {
            return new Evaluation(Optional.empty(), Optional.of(new Problem(kind, List.of(args))));
        }
    }

    private static final int MAX_LINKS = 64;

    public static final MapCodec<LinkedUnitsShape> CODEC = RecordCodecBuilder.<LinkedUnitsShape>mapCodec(instance -> instance.group(
            Pattern.CODEC.fieldOf("unit").forGetter(LinkedUnitsShape::unit),
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("unit_trigger").forGetter(LinkedUnitsShape::unitTrigger),
            BuiltInRegistries.BLOCK.byNameCodec().listOf(1, 8).fieldOf("link").forGetter(LinkedUnitsShape::links),
            Range.CODEC.fieldOf("units").forGetter(LinkedUnitsShape::units),
            Codec.intRange(1, MAX_LINKS).fieldOf("max_links").forGetter(LinkedUnitsShape::maxLinks),
            Substitute.LIST_CODEC.optionalFieldOf("substitutes", List.of()).forGetter(LinkedUnitsShape::substitutes),
            Codec.INT.optionalFieldOf("planned_units").forGetter(shape -> Optional.of(shape.plannedUnits()))
    ).apply(instance, (unit, unitTrigger, links, units, maxLinks, substitutes, plannedUnits) ->
            new LinkedUnitsShape(unit, unitTrigger, links, units, maxLinks, substitutes, plannedUnits.orElse(units.min()))));

    public static final StreamCodec<RegistryFriendlyByteBuf, LinkedUnitsShape> STREAM_CODEC = NeoForgeStreamCodecs.composite(
            Pattern.STREAM_CODEC, LinkedUnitsShape::unit,
            ByteBufCodecs.registry(Registries.BLOCK), LinkedUnitsShape::unitTrigger,
            ByteBufCodecs.registry(Registries.BLOCK).apply(ByteBufCodecs.list(8)), LinkedUnitsShape::links,
            Range.STREAM_CODEC, LinkedUnitsShape::units,
            ByteBufCodecs.VAR_INT, LinkedUnitsShape::maxLinks,
            Substitute.LIST_STREAM_CODEC, LinkedUnitsShape::substitutes,
            ByteBufCodecs.VAR_INT, LinkedUnitsShape::plannedUnits,
            LinkedUnitsShape::new);

    private final Pattern unit;
    private final Block unitTrigger;
    private final List<Block> links;
    private final Range units;
    private final int maxLinks;
    private final List<Substitute> substitutes;
    private final int plannedUnits;
    private final TemplateShape unitShape;

    public LinkedUnitsShape(Pattern unit, Block unitTrigger, List<Block> links, Range units, int maxLinks) {
        this(unit, unitTrigger, links, units, maxLinks, List.of(), units.min());
    }

    /**
     * @param substitutes  apply to each unit on its own (spec 028: a firebox at each kiln's energy port)
     * @param plannedUnits how many units the plan and the hologram show: more than the minimum when the smallest
     *                     structure forms but runs no recipe of the game
     */
    public LinkedUnitsShape(Pattern unit, Block unitTrigger, List<Block> links, Range units, int maxLinks, List<Substitute> substitutes, int plannedUnits) {
        if (units.min() < 1 || units.min() > units.max()) {
            throw new IllegalArgumentException("bad unit range: " + units.min() + " to " + units.max());
        }
        if (plannedUnits < units.min() || plannedUnits > units.max()) {
            throw new IllegalArgumentException("planned_units must be " + units.min() + " to " + units.max() + ", got " + plannedUnits);
        }
        if (maxLinks < 1 || maxLinks > MAX_LINKS) {
            throw new IllegalArgumentException("max_links must be 1 to " + MAX_LINKS + ", got " + maxLinks);
        }
        if (links.isEmpty()) {
            throw new IllegalArgumentException("a structure of linked units needs a link block");
        }
        this.unit = unit;
        this.unitTrigger = unitTrigger;
        this.links = List.copyOf(links);
        this.units = units;
        this.maxLinks = maxLinks;
        this.substitutes = List.copyOf(substitutes);
        this.plannedUnits = plannedUnits;
        this.unitShape = TemplateShape.of(unit.blocks(), unitTrigger, this.substitutes);
    }

    public List<Substitute> substitutes() {
        return substitutes;
    }

    public Pattern unit() {
        return unit;
    }

    public Block unitTrigger() {
        return unitTrigger;
    }

    public List<Block> links() {
        return links;
    }

    public Range units() {
        return units;
    }

    public int maxLinks() {
        return maxLinks;
    }

    public int plannedUnits() {
        return plannedUnits;
    }

    @Override
    public Optional<Formation> match(BlockGetter level, BlockPos trigger) {
        return evaluate(level, trigger).formation();
    }

    @Override
    public Optional<Component> problem(BlockGetter level, BlockPos trigger, Component machine) {
        return evaluate(level, trigger).problem().map(problem -> problem.message(machine));
    }

    public Evaluation evaluate(BlockGetter level, BlockPos trigger) {
        Network network = walk(level, trigger);
        if (network.overflow()) {
            return Evaluation.failed(Problem.Kind.TOO_MANY_LINKS, maxLinks);
        }
        if (network.sharedHub()) {
            return Evaluation.failed(Problem.Kind.SHARED_LINK);
        }
        if (network.links().isEmpty()) {
            return Evaluation.failed(Problem.Kind.NO_LINK);
        }
        int found = network.unitTriggers().size();
        if (found > units.max()) {
            return Evaluation.failed(Problem.Kind.UNIT_COUNT, units.min(), units.max(), found);
        }
        Set<BlockPos> positions = new LinkedHashSet<>();
        positions.add(trigger.immutable());
        positions.addAll(network.links());
        int incomplete = 0;
        for (BlockPos unitTriggerPos : network.unitTriggers()) {
            Optional<Formation> unitFormation = unitShape.match(level, unitTriggerPos);
            if (unitFormation.isEmpty() || unitFormation.get().positions().stream().anyMatch(positions::contains)) {
                incomplete++;
            } else {
                positions.addAll(unitFormation.get().positions());
            }
        }
        if (incomplete > 0) {
            return Evaluation.failed(Problem.Kind.UNIT_INCOMPLETE, incomplete);
        }
        if (found < units.min()) {
            return Evaluation.failed(Problem.Kind.UNIT_COUNT, units.min(), units.max(), found);
        }
        return new Evaluation(Optional.of(new Formation(trigger, network.facing(), false, List.copyOf(positions), found)), Optional.empty());
    }

    @Override
    public PartChoice choice(BlockState expected, int aboveTrigger) {
        return unitShape.choice(expected, aboveTrigger);
    }

    @Override
    public Optional<Component> sizes() {
        return Optional.of(Component.translatable("gui.arffornia.plan.sizes.units", units.min(), units.max()));
    }

    /**
     * What each unit already touching the network still lacks, its front turned towards the link it touches, then the
     * units still needed to reach the planned number, each on a free side of the hub with its link.
     */
    @Override
    public List<BlockPlacement> missing(BlockGetter level, BlockPos trigger, Direction preferredFacing) {
        Network network = walk(level, trigger);
        if (network.overflow() || network.sharedHub() || network.unitTriggers().size() > units.max()) {
            return List.of();
        }
        List<BlockPlacement> missing = new ArrayList<>();
        for (BlockPos unitTriggerPos : network.unitTriggers()) {
            missing.addAll(unitShape.missingFacing(level, unitTriggerPos, towardsNetwork(level, trigger, unitTriggerPos, network.links())));
        }
        addNeededUnits(level, trigger, network, preferredFacing, missing);
        return missing;
    }

    private void addNeededUnits(BlockGetter level, BlockPos hub, Network network, Direction preferredFacing, List<BlockPlacement> missing) {
        int needed = plannedUnits - network.unitTriggers().size();
        if (needed <= 0) {
            return;
        }
        Set<BlockPos> taken = new HashSet<>(network.links());
        taken.add(hub);
        missing.forEach(placement -> taken.add(placement.pos()));
        network.unitTriggers().forEach(unitPos -> unitShape.match(level, unitPos).ifPresent(unit -> taken.addAll(unit.positions())));
        Direction player = preferredFacing.getAxis().isHorizontal() ? preferredFacing : Direction.NORTH;
        Direction first = network.links().isEmpty() ? player.getClockWise() : network.facing();
        List<List<BlockPlacement>> candidates = new ArrayList<>();
        for (Direction side : List.of(first, first.getOpposite(), first.getClockWise(), first.getCounterClockWise())) {
            BlockPos end = hub.relative(side);
            while (network.links().contains(end)) {
                end = end.relative(side);
            }
            if (network.unitTriggers().contains(end)) {
                continue;
            }
            List<BlockPlacement> unit = new ArrayList<>();
            if (end.equals(hub.relative(side))) {
                unit.add(new BlockPlacement(end, links.getFirst().defaultBlockState()));
                end = end.relative(side);
            }
            unit.addAll(unitShape.missingFacing(level, end, side.getOpposite()));
            candidates.add(unit);
        }
        // A unit already begun stays in the plan: the order of the sides follows the first link, which changes while building.
        candidates.sort(Comparator.comparing((List<BlockPlacement> unit) -> unit.stream().anyMatch(placement -> placement.state().is(unitTrigger))).thenComparing(List::size));
        for (List<BlockPlacement> unit : candidates) {
            if (needed > 0 && unit.stream().noneMatch(placement -> taken.contains(placement.pos()))) {
                unit.forEach(placement -> taken.add(placement.pos()));
                missing.addAll(unit);
                needed--;
            }
        }
    }

    private Direction towardsNetwork(BlockGetter level, BlockPos hub, BlockPos unitTriggerPos, Set<BlockPos> network) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos next = unitTriggerPos.relative(direction);
            if (next.equals(hub) || network.contains(next)) {
                return direction;
            }
        }
        return Direction.NORTH;
    }

    private boolean isLink(BlockState state) {
        return links.contains(state.getBlock());
    }

    /**
     * @param links        link blocks connected to the hub, in the order found
     * @param unitTriggers unit triggers touching the hub or a link from the side
     * @param facing       the side of the hub its first link leaves from
     * @param overflow     more links than allowed
     * @param sharedHub    the links also reach another hub of the same kind
     */
    private record Network(Set<BlockPos> links, Set<BlockPos> unitTriggers, Direction facing, boolean overflow, boolean sharedHub) {
    }

    /**
     * The hub the unit trigger at {@code unitTriggerPos} is linked to, or the one whose plan asks for a link between the
     * two: a unit may be built before its link.
     */
    Optional<BlockPos> hubOf(BlockGetter level, BlockPos unitTriggerPos, Block hub) {
        Set<BlockPos> seen = new HashSet<>(List.of(unitTriggerPos));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(unitTriggerPos));
        int found = 0;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                BlockState state = level.getBlockState(next);
                if (state.is(hub)) {
                    return Optional.of(next);
                }
                if (isLink(state) && seen.add(next) && ++found <= MAX_LINKS) {
                    queue.add(next);
                }
            }
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos beyond = unitTriggerPos.relative(direction, 2);
            BlockState state = level.getBlockState(beyond);
            if (state.is(hub) && missing(level, beyond, Multiblocks.planFacing(state)).stream()
                    .anyMatch(placement -> placement.pos().equals(unitTriggerPos.relative(direction)) && isLink(placement.state()))) {
                return Optional.of(beyond);
            }
        }
        return Optional.empty();
    }

    private Network walk(BlockGetter level, BlockPos hub) {
        Block hubBlock = level.getBlockState(hub).getBlock();
        Set<BlockPos> found = new LinkedHashSet<>();
        Set<BlockPos> unitTriggers = new LinkedHashSet<>();
        Set<BlockPos> seen = new HashSet<>(List.of(hub));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(hub));
        Direction facing = null;
        boolean sharedHub = false;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                if (!seen.add(next)) {
                    continue;
                }
                BlockState state = level.getBlockState(next);
                if (isLink(state)) {
                    if (found.size() == maxLinks) {
                        return new Network(found, unitTriggers, Direction.NORTH, true, sharedHub);
                    }
                    found.add(next.immutable());
                    queue.add(next);
                    if (facing == null && pos.equals(hub)) {
                        facing = direction;
                    }
                } else if (state.is(unitTrigger)) {
                    unitTriggers.add(next.immutable());
                } else if (state.is(hubBlock)) {
                    sharedHub = true;
                }
            }
        }
        return new Network(found, unitTriggers, facing != null ? facing : Direction.NORTH, false, sharedHub);
    }
}
