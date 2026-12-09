package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElevatorLayoutTest {
    @Test
    void everyCellIsUniqueAndInsideTheFootprint() {
        Set<BlockPos> seen = new HashSet<>();

        for (ElevatorLayout.Cell cell : ElevatorLayout.all()) {
            assertTrue(ElevatorLayout.inFootprint(cell.local()), "outside the footprint: " + cell);
            assertTrue(seen.add(cell.local()), "two phases claim " + cell.local());
        }

        assertFalse(seen.contains(BlockPos.ZERO), "the controller's cell stays free");
        assertFalse(seen.contains(ElevatorLayout.consoleLocal()), "the console's cell stays free");
    }

    @Test
    void theFinishedElevatorIsThirtyTwoBlocksHigh() {
        int top = ElevatorLayout.all().stream().mapToInt(cell -> cell.local().getY()).max().orElseThrow();

        assertEquals(ElevatorLayout.HEIGHT - 1, top);
    }

    @Test
    void theFoundationCoversTheWholeBase() {
        long floor = ElevatorLayout.cells(ElevatorPhases.FOUNDATION).stream().filter(cell -> cell.local().getY() == 0).count();

        assertEquals((2L * ElevatorLayout.HALF_WIDTH + 1) * ElevatorLayout.DEPTH - 1, floor);
    }

    @Test
    void eachPhaseAddsBlocks() {
        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            assertFalse(ElevatorLayout.cells(phase).isEmpty(), "phase " + phase);
        }
        assertTrue(ElevatorLayout.cells(ElevatorPhases.KIT).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void worldAndLocalPositionsRoundTripForEveryFacing(Direction facing) {
        BlockPos controller = new BlockPos(100, 64, -40);

        for (ElevatorLayout.Cell cell : ElevatorLayout.all()) {
            BlockPos world = ElevatorLayout.toWorld(controller, facing, cell.local());
            assertEquals(cell.local(), ElevatorLayout.toLocal(controller, facing, world));
        }
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void theElevatorStandsBehindItsControllerAwayFromThePlayer(Direction facing) {
        BlockPos controller = BlockPos.ZERO;

        BlockPos centre = ElevatorLayout.toWorld(controller, facing, new BlockPos(0, 0, ElevatorLayout.CENTRE_Z));

        assertEquals(controller.relative(facing.getOpposite(), ElevatorLayout.CENTRE_Z), centre);
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void renderBoxIsTheFootprintWithItsFarEdgeIncludedAndOneBlockOfMargin(Direction facing) {
        BlockPos controller = new BlockPos(100, 64, -40);
        var footprint = ElevatorLayout.footprint(controller, facing);

        AABB box = ElevatorLayout.renderBox(controller, facing);

        assertEquals(new AABB(footprint.minX() - 1, footprint.minY() - 1, footprint.minZ() - 1,
                footprint.maxX() + 2, footprint.maxY() + 2, footprint.maxZ() + 2), box);
    }
}
