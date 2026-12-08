package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Whether a Space Elevator fits where a player aims its kit: every cell of the finished Elevator free of solid blocks
 * (grass, flowers, snow layers and the like are replaced), and most of the base resting on solid ground. The client
 * draws the same check as the placement preview, so what is green is what the server accepts.
 */
public final class ElevatorSite {
    /** At least this share of the base's cells must stand on something solid (machines plan v2 section 7.3). */
    public static final double MIN_SUPPORTED = 0.7;

    /**
     * @param blocked     cells of the finished Elevator taken by a block that is not replaced on placement
     * @param unsupported base cells with nothing solid under them
     * @param baseCells   how many cells the base has
     */
    public record Check(List<BlockPos> blocked, List<BlockPos> unsupported, int baseCells) {
        public boolean fits() {
            return blocked.isEmpty() && supported();
        }

        public boolean supported() {
            return baseCells - unsupported.size() >= Math.ceil(baseCells * MIN_SUPPORTED);
        }

        /** Why the kit cannot be placed here, for the action bar. */
        public Optional<Component> problem() {
            if (!blocked.isEmpty()) {
                BlockPos first = blocked.getFirst();
                return Optional.of(Component.translatable("chat.arffornia.space_elevator.site_blocked", blocked.size(),
                        first.getX(), first.getY(), first.getZ()));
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

    public static Check check(BlockGetter level, BlockPos controller, Direction facing) {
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
        List<BlockPos> unsupported = new ArrayList<>();
        int base = 0;
        for (int x = -ElevatorLayout.HALF_WIDTH; x <= ElevatorLayout.HALF_WIDTH; x++) {
            for (int z = 0; z < ElevatorLayout.DEPTH; z++) {
                base++;
                BlockPos below = ElevatorLayout.toWorld(controller, facing, new BlockPos(x, -1, z));
                if (!isSolidGround(level, below)) {
                    unsupported.add(below);
                }
            }
        }
        return new Check(List.copyOf(blocked), List.copyOf(unsupported), base);
    }

    /** A block the Elevator may build over: air, plants, snow layers, fluids. */
    public static boolean isFree(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced();
    }

    private static boolean isSolidGround(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP);
    }
}
