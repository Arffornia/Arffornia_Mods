package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What the sheet of a machine shows: its plan, with the blocks the player chose where the plan leaves a choice.
 *
 * @param pattern the plan as defined
 * @param plan    the same plan with the player's choices
 */
public record MachineSheet(MultiblockPlan pattern, MultiblockPlan plan) {
    private static final Set<PortKind> DRIVES = Set.of(PortKind.FIREBOX, PortKind.ENERGY_INPUT);
    private static final Map<ResourceLocation, Map<Block, Block>> CHOSEN = new HashMap<>();

    /** A way in, a way out or the controller, and the side it looks to. */
    public record Port(BlockPlacement block, Direction front) {
    }

    public static Optional<MultiblockDefinition> definition(String machine) {
        return MultiblockDefinitions.client().stream().filter(definition -> definition.id().getPath().equals(machine)).findFirst();
    }

    /** Every machine the server described, the smallest first: that is all a machine needs to have a sheet. */
    public static List<MultiblockDefinition> machines() {
        return MultiblockDefinitions.client().stream().sorted(Comparator.<MultiblockDefinition>comparingInt(definition -> MultiblockPlan.of(definition).blocks().size())
                .thenComparing(MultiblockDefinition::id)).toList();
    }

    public static MachineSheet of(MultiblockDefinition definition) {
        MultiblockPlan pattern = MultiblockPlan.of(definition);
        Map<Block, Block> chosen = CHOSEN.getOrDefault(definition.id(), Map.of());
        List<BlockPlacement> blocks = pattern.blocks().stream().map(block -> chosen.containsKey(block.state().getBlock())
                ? new BlockPlacement(block.pos(), inPlaceOf(block.state(), chosen.get(block.state().getBlock()))) : block).toList();
        return new MachineSheet(pattern, new MultiblockPlan(definition, blocks, pattern.trigger()));
    }

    /** Puts {@code wanted} where the plan would have another block of the same group. */
    public void choose(Block wanted) {
        pattern.blocks().stream().map(block -> block.state().getBlock()).distinct().filter(asked -> group(asked).contains(wanted)).findFirst()
                .ifPresent(asked -> CHOSEN.computeIfAbsent(pattern.definition().id(), id -> new HashMap<>()).put(asked, wanted));
    }

    /** The same counts, with the blocks the player chose in the place of those the plan asks for. */
    public Map<Block, Integer> chosen(Map<Block, Integer> asked) {
        Map<Block, Block> chosen = CHOSEN.getOrDefault(pattern.definition().id(), Map.of());
        Map<Block, Integer> counts = new LinkedHashMap<>();
        asked.forEach((block, count) -> counts.merge(chosen.getOrDefault(block, block), count, Integer::sum));
        return counts;
    }

    /** {@code block} in the place of {@code asked}, looking the same way. */
    static BlockState inPlaceOf(BlockState asked, Block block) {
        return asked.is(block) ? asked : turned(block, front(asked));
    }

    private static BlockState turned(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(PortBlock.FACING)) {
            return state.setValue(PortBlock.FACING, front);
        }
        if (!state.hasProperty(BlockStateProperties.AXIS)) {
            return state;
        }
        // the front of Create's port is the positive end of its axis until it is turned round
        BlockState along = state.setValue(BlockStateProperties.AXIS, front.getAxis());
        return front.getAxisDirection() == Direction.AxisDirection.POSITIVE ? along : along.rotate(Rotation.CLOCKWISE_180);
    }

    private static Direction front(BlockState state) {
        return state.hasProperty(PortBlock.FACING) ? state.getValue(PortBlock.FACING)
                : state.hasProperty(ControllerBlock.FACING) ? state.getValue(ControllerBlock.FACING) : Direction.NORTH;
    }

    /** The blocks of which one is enough, {@code asked} first. */
    private List<Block> group(Block asked) {
        return pattern.blocks().stream().filter(block -> block.state().is(asked)).findFirst().map(block -> pattern.choice(block).candidates(asked)).orElse(List.of(asked));
    }

    /** The blocks the player may put in the place of {@code block}, itself included; empty when there is no choice. */
    public List<Block> options(Block block) {
        return pattern.blocks().stream().map(placed -> placed.state().getBlock()).distinct().map(this::group)
                .filter(group -> group.size() > 1 && group.contains(block)).findFirst().orElse(List.of());
    }

    /** The block that powers the machine; Create's is no port of ours, but the player had to choose it. */
    public Optional<Block> drive() {
        return plan.blocks().stream().map(block -> block.state().getBlock())
                .filter(block -> block instanceof PortBlock port ? DRIVES.contains(port.kind()) : !options(block).isEmpty()).findFirst();
    }

    /** Whether the drive the player chose is fed with FE; a fire or a shaft hides that cost from them. */
    public boolean takesEnergy() {
        return drive().map(block -> block instanceof PortBlock port && port.kind() == PortKind.ENERGY_INPUT).orElse(true);
    }

    /** What the machine also accepts, in a limited number, without needing it. */
    public List<Block> extras() {
        return pattern.blocks().stream().flatMap(block -> pattern.choice(block).extras().stream()).distinct().toList();
    }

    public List<Port> ports() {
        List<Port> ports = new ArrayList<>();
        for (int i = 0; i < plan.blocks().size(); i++) {
            BlockState asked = pattern.blocks().get(i).state();
            if (asked.getBlock() instanceof PortBlock || asked.is(pattern.definition().trigger())) {
                ports.add(new Port(plan.blocks().get(i), front(asked)));
            }
        }
        return ports;
    }

    /** How many of each block, on one layer counted from 1 or, with 0, in the whole machine. */
    public Map<Block, Integer> needs(int layer) {
        Map<Block, Integer> needs = new LinkedHashMap<>(plan.counts());
        if (layer > 0) {
            needs.replaceAll((block, all) -> (int) plan.blocks().stream().filter(placed -> placed.pos().getY() == layer - 1 && placed.state().is(block)).count());
            needs.values().removeIf(count -> count == 0);
        }
        return needs;
    }
}
