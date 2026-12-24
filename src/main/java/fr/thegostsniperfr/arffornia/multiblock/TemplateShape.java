package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A fixed structure read from a structure template. The template is authored with its front facing north; it matches in
 * the four horizontal rotations and their mirror images. Blocks are compared by type, not by state; {@link Substitute}s
 * let a position take other blocks too.
 */
public final class TemplateShape implements MultiblockShape {
    private static final List<Orientation> ORIENTATIONS = orientations();

    private final List<BlockPlacement> blocks;
    private final BlockPos triggerPos;
    private final List<Substitute> substitutes;
    private final int minY;

    private TemplateShape(List<BlockPlacement> blocks, BlockPos triggerPos, List<Substitute> substitutes) {
        this.blocks = PortBlock.turnedOutwards(blocks);
        this.triggerPos = triggerPos;
        this.substitutes = List.copyOf(substitutes);
        this.minY = blocks.stream().mapToInt(block -> block.pos().getY()).min().orElse(0);
    }

    /** Fails when the template does not contain {@code trigger} exactly once. */
    public static TemplateShape of(List<BlockPlacement> blocks, Block trigger) {
        return of(blocks, trigger, List.of());
    }

    /** Fails when the template does not contain {@code trigger} exactly once. */
    public static TemplateShape of(List<BlockPlacement> blocks, Block trigger, List<Substitute> substitutes) {
        List<BlockPos> triggers = blocks.stream().filter(block -> block.state().is(trigger)).map(BlockPlacement::pos).toList();
        if (triggers.size() != 1) {
            throw new IllegalArgumentException("the template must contain its trigger block exactly once, found " + triggers.size());
        }
        return new TemplateShape(blocks, triggers.getFirst(), substitutes);
    }

    public List<BlockPlacement> blocks() {
        return blocks;
    }

    public List<Substitute> substitutes() {
        return substitutes;
    }

    @Override
    public Optional<Formation> match(BlockGetter level, BlockPos trigger) {
        for (Orientation orientation : ORIENTATIONS) {
            if (countMatching(level, trigger, orientation, true) == blocks.size()) {
                List<BlockPos> positions = blocks.stream().map(block -> worldPos(trigger, block.pos(), orientation)).toList();
                return Optional.of(new Formation(trigger, orientation.facing(), orientation.mirror() != Mirror.NONE, positions));
            }
        }
        return Optional.empty();
    }

    @Override
    public Optional<Direction> mouth(Formation formation, BlockPos pos) {
        Orientation built = ORIENTATIONS.stream().filter(orientation -> orientation.facing() == formation.facing()
                && (orientation.mirror() != Mirror.NONE) == formation.mirrored()).findFirst().orElseThrow();
        return blocks.stream().filter(block -> block.state().getBlock() instanceof PortBlock && worldPos(formation.trigger(), block.pos(), built).equals(pos)).findFirst()
                .map(block -> block.state().mirror(built.mirror()).rotate(built.rotation()).getValue(PortBlock.FACING));
    }

    @Override
    public List<BlockPlacement> missing(BlockGetter level, BlockPos trigger, Direction preferredFacing) {
        return missing(level, trigger, preferredFacing, ORIENTATIONS);
    }

    /** Like {@link #missing}, for a template whose front must look to {@code facing} whatever stands around it. */
    List<BlockPlacement> missingFacing(BlockGetter level, BlockPos trigger, Direction facing) {
        return missing(level, trigger, facing, ORIENTATIONS.stream().filter(orientation -> orientation.facing() == facing).toList());
    }

    private List<BlockPlacement> missing(BlockGetter level, BlockPos trigger, Direction preferredFacing, List<Orientation> orientations) {
        Orientation best = orientations.stream().filter(orientation -> orientation.facing() == preferredFacing).findFirst().orElseThrow();
        int bestMatching = countMatching(level, trigger, best, false);
        // A stray block never turns the plan. A structure built another way and all but finished does: it lacks one block, not half of them.
        for (Orientation orientation : orientations) {
            int matching = countMatching(level, trigger, orientation, false);
            if (matching >= blocks.size() - 1 && matching > bestMatching) {
                best = orientation;
                bestMatching = matching;
            }
        }
        List<BlockPlacement> missing = new ArrayList<>();
        int[] used = new int[substitutes.size()];
        for (BlockPlacement block : blocks) {
            BlockPos pos = worldPos(trigger, block.pos(), best);
            if (!fits(block, level.getBlockState(pos).getBlock(), used) || overLimit(used)) {
                missing.add(new BlockPlacement(pos, block.state().mirror(best.mirror()).rotate(best.rotation())));
            }
        }
        return missing;
    }

    @Override
    public PartChoice choice(BlockState expected, int aboveTrigger) {
        int y = triggerPos.getY() - minY + aboveTrigger;
        List<PartChoice.Alternative> alternatives = new ArrayList<>();
        for (Substitute substitute : substitutes) {
            for (Block with : substitute.with()) {
                if (substitute.accepts(expected.getBlock(), with, y)) {
                    alternatives.add(new PartChoice.Alternative(with, substitute.max()));
                }
            }
        }
        return new PartChoice(List.copyOf(alternatives), List.of(), List.of());
    }

    /** How many positions hold their block or an accepted substitute; with {@code limited}, 0 when a substitute is over its limit. */
    private int countMatching(BlockGetter level, BlockPos trigger, Orientation orientation, boolean limited) {
        int[] used = new int[substitutes.size()];
        int matching = 0;
        for (BlockPlacement block : blocks) {
            if (fits(block, level.getBlockState(worldPos(trigger, block.pos(), orientation)).getBlock(), used)) {
                matching++;
            }
        }
        if (limited) {
            for (int i = 0; i < used.length; i++) {
                if (used[i] > substitutes.get(i).limit()) {
                    return 0;
                }
            }
        }
        return matching;
    }

    /** A substitute past its limit is shown as missing: the pattern's own block goes there. */
    private boolean overLimit(int[] used) {
        for (int i = 0; i < used.length; i++) {
            if (used[i] > substitutes.get(i).limit()) {
                used[i]--;
                return true;
            }
        }
        return false;
    }

    /** Whether {@code found} may stand at {@code block}'s position; counts the substitute used into {@code used} when given. */
    private boolean fits(BlockPlacement block, Block found, int @Nullable [] used) {
        Block expected = block.state().getBlock();
        if (found == expected) {
            return true;
        }
        int y = block.pos().getY() - minY;
        for (int i = 0; i < substitutes.size(); i++) {
            if (substitutes.get(i).accepts(expected, found, y)) {
                if (used != null) {
                    used[i]++;
                }
                return true;
            }
        }
        return false;
    }

    private BlockPos worldPos(BlockPos trigger, BlockPos templatePos, Orientation orientation) {
        return trigger.offset(StructureTemplate.transform(templatePos.subtract(triggerPos), orientation.mirror(), orientation.rotation(), BlockPos.ZERO));
    }

    private static List<Orientation> orientations() {
        List<Orientation> orientations = new ArrayList<>();
        for (Mirror mirror : List.of(Mirror.NONE, Mirror.FRONT_BACK)) {
            for (Rotation rotation : Rotation.values()) {
                orientations.add(new Orientation(rotation, mirror));
            }
        }
        return List.copyOf(orientations);
    }

    /** Mirroring across the x axis flips left and right of a north-facing template; the front stays the front. */
    private record Orientation(Rotation rotation, Mirror mirror) {
        Direction facing() {
            return rotation.rotate(Direction.NORTH);
        }
    }
}
