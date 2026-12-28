package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Whether a Space Elevator fits where a player aims its kit: every cell of the finished Elevator free of solid blocks
 * (grass, flowers, snow layers and the like are replaced), and most of the base resting on solid ground. Flat land of
 * that size is rare: hollows are filled with earth, and over a bump the site goes up a little instead of being refused.
 * The client draws the same check as the placement preview, so what is green is what the server accepts.
 */
public final class ElevatorSite {
    /** At least this share of the base's cells must stand on something solid (machines plan v2 section 7.3). */
    public static final double MIN_SUPPORTED = 0.7;

    /** How deep earth fills under the base, and so how far a site goes up to clear the bumps of the ground. */
    public static final int MAX_FILL = 3;

    /** Earth comes with the kit, but it shows: this much of it is as bad as one block the player has to clear. */
    private static final int FILL_WORTH_A_BLOCK = 4;

    /** Where a kit goes: {@code lift} blocks over the aimed place. */
    public record Spot(BlockPos controller, int lift, Check check) {
    }

    /**
     * @param fill        free cells under the base that earth fills when the kit is placed
     * @param blocked     cells of the finished Elevator taken by a block that is not replaced on placement
     * @param unsupported base cells with nothing solid under them within {@link #MAX_FILL} blocks
     * @param baseCells   how many cells the base has
     */
    public record Check(List<BlockPos> blocked, List<BlockPos> unsupported, List<BlockPos> fill, int baseCells) {
        public boolean fits() {
            return blocked.isEmpty() && supported();
        }

        public boolean supported() {
            return baseCells - unsupported.size() >= Math.ceil(baseCells * MIN_SUPPORTED);
        }

        private int work() {
            return blocked.size() * FILL_WORTH_A_BLOCK + fill.size();
        }

        /** Why the kit cannot be placed here, for the action bar. */
        public Optional<Component> problem() {
            if (!blocked.isEmpty()) {
                BlockPos first = blocked.getFirst();
                return Optional.of(blocked.size() == 1
                        ? Component.translatable("chat.arffornia.space_elevator.site_blocked_one", first.getX(), first.getY(), first.getZ())
                        : Component.translatable("chat.arffornia.space_elevator.site_blocked", blocked.size(), first.getX(), first.getY(), first.getZ()));
            }
            if (!supported()) {
                return Optional.of(Component.translatable("chat.arffornia.space_elevator.site_unsupported",
                        baseCells - unsupported.size(), baseCells));
            }
            return Optional.empty();
        }
    }

    private ElevatorSite() {
    }

    /**
     * The place with the least work, from the aimed one up to {@link #MAX_FILL} blocks over it, when only the ground is
     * in the way. A few blocks to clear leave the site on the ground: it is not worth a plateau of earth.
     */
    public static Spot spot(Level level, BlockPos aimed, Direction facing) {
        Spot best = new Spot(aimed, 0, check(level, aimed, facing));
        if (best.check().blocked().isEmpty() || best.check().blocked().stream().anyMatch(pos -> pos.getY() >= aimed.getY() + MAX_FILL)) {
            return best;
        }
        for (int lift = 1; lift <= MAX_FILL; lift++) {
            Check check = check(level, aimed.above(lift), facing);
            if (check.supported() && check.work() < best.check().work()) {
                best = new Spot(aimed.above(lift), lift, check);
            }
            if (check.fits()) {
                break;
            }
        }
        return best;
    }

    public static Check check(Level level, BlockPos controller, Direction facing) {
        List<BlockPos> blocked = new ArrayList<>();
        if (!isFree(level, controller)) {
            blocked.add(controller);
        }
        BlockPos console = ElevatorLayout.toWorld(controller, facing, ElevatorLayout.consoleLocal());
        if (!isFree(level, console)) {
            blocked.add(console);
        }
        for (ElevatorLayout.Cell cell : ElevatorLayout.all()) {
            BlockPos pos = ElevatorLayout.toWorld(controller, facing, cell.local());
            if (!isFree(level, pos)) {
                blocked.add(pos);
            }
        }
        BoundingBox footprint = ElevatorLayout.footprint(controller, facing, 0);
        for (SpaceElevatorBlockEntity other : elevatorsNear(level, controller, 2 * ElevatorLayout.REACH)) {
            if (!other.getBlockPos().equals(controller) && ElevatorLayout.footprint(other.getBlockPos(), other.facing(), other.level()).intersects(footprint)) {
                blocked.add(other.getBlockPos());
            }
        }
        List<BlockPos> unsupported = new ArrayList<>();
        List<BlockPos> fill = new ArrayList<>(hollowUnder(level, controller).orElse(List.of()));
        int base = 0;
        for (ElevatorLayout.Cell cell : ElevatorLayout.all()) {
            if (cell.isPart() && cell.local().getY() == 0) {
                base++;
                BlockPos foot = ElevatorLayout.toWorld(controller, facing, cell.local());
                hollowUnder(level, foot).ifPresentOrElse(fill::addAll, () -> unsupported.add(foot.below()));
            }
        }
        return new Check(List.copyOf(blocked), List.copyOf(unsupported), fill.stream().distinct().toList(), base);
    }

    /** The Space Elevators whose controller stands in a loaded chunk within {@code reach} blocks of {@code pos}, horizontally. */
    public static List<SpaceElevatorBlockEntity> elevatorsNear(Level level, BlockPos pos, int reach) {
        List<SpaceElevatorBlockEntity> found = new ArrayList<>();
        for (int cx = SectionPos.blockToSectionCoord(pos.getX() - reach); cx <= SectionPos.blockToSectionCoord(pos.getX() + reach); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(pos.getZ() - reach); cz <= SectionPos.blockToSectionCoord(pos.getZ() + reach); cz++) {
                if (level.hasChunk(cx, cz)) {
                    for (BlockEntity entity : level.getChunk(cx, cz).getBlockEntities().values()) {
                        if (entity instanceof SpaceElevatorBlockEntity elevator) {
                            found.add(elevator);
                        }
                    }
                }
            }
        }
        return found;
    }

    /** A block the Elevator may build over: air, plants, snow layers, fluids; never beyond the world's height. */
    public static boolean isFree(BlockGetter level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced();
    }

    /** The free cells between {@code foot} and the ground, none when it rests on it; empty when there is no ground within {@link #MAX_FILL} blocks. */
    private static Optional<List<BlockPos>> hollowUnder(BlockGetter level, BlockPos foot) {
        List<BlockPos> hollow = new ArrayList<>();
        BlockPos below = foot.below();
        while (hollow.size() < MAX_FILL && !isSolidGround(level, below) && isFree(level, below)) {
            hollow.add(below);
            below = below.below();
        }
        return isSolidGround(level, below) ? Optional.of(hollow) : Optional.empty();
    }

    private static boolean isSolidGround(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP);
    }
}
