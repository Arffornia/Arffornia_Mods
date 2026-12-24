package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElevatorLayoutTest {
    private static final BlockPos CONTROLLER = new BlockPos(100, 64, -40);

    @Test
    void everyLevelHasAPortPerStand() {
        for (RocketSite.Level level : RocketSite.LEVELS) {
            assertEquals(level.stands().size(), ElevatorLayout.itemPorts(level.index()).size(), "level " + level.index());
        }
    }

    @Test
    void noCellIsListedTwiceNorInThePostsPlace() {
        for (RocketSite.Level level : RocketSite.LEVELS) {
            Set<BlockPos> seen = new HashSet<>(List.of(BlockPos.ZERO, ElevatorLayout.consoleLocal()));
            for (ElevatorLayout.Cell cell : ElevatorLayout.upTo(level.index(), ElevatorPhases.LAST)) {
                assertTrue(seen.add(cell.local()), "level " + level.index() + " " + cell.local());
            }
        }
    }

    @Test
    void localAndWorldAreEachOthersInverseForEveryFacing() {
        BlockPos local = new BlockPos(5, 3, -7);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            assertEquals(local, ElevatorLayout.toLocal(CONTROLLER, facing, ElevatorLayout.toWorld(CONTROLLER, facing, local)), facing.toString());
        }
    }

    /** The half of a block nearest the front must stay nearest the front, whichever way the site is turned. */
    @Test
    void solidEighthsTurnWithTheSite() {
        int front = 0b11110000;
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            int turned = ElevatorLayout.turned(front, facing);
            for (int bit = 0; bit < 8; bit++) {
                double x = (bit & 1) - 0.5, z = (bit >> 2) - 0.5;
                boolean isInFront = x * facing.getStepX() + z * facing.getStepZ() > 0;
                assertEquals(isInFront, (turned & 1 << bit) != 0, facing + " bit " + bit);
            }
        }
    }

    @Test
    void theQuayIsInFrontOfThePostAndTheTowerBehindIt() {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlockPos port = ElevatorLayout.toWorld(CONTROLLER, facing, ElevatorLayout.itemPorts(0).getFirst()).subtract(CONTROLLER);
            BlockPos tower = ElevatorLayout.toWorld(CONTROLLER, facing, ElevatorLayout.cells(ElevatorPhases.TOWER).getLast().local()).subtract(CONTROLLER);

            assertTrue(port.getX() * facing.getStepX() + port.getZ() * facing.getStepZ() > 0, facing + " port " + port);
            assertTrue(tower.getX() * facing.getStepX() + tower.getZ() * facing.getStepZ() < 0, facing + " tower " + tower);
        }
    }

    /** Players build right up to the pad: a later level may only grow upwards. */
    @Test
    void noLevelLeavesTheTwentyFourByThirtyGround() {
        for (RocketSite.Level level : RocketSite.LEVELS) {
            for (RocketSite.Cell cell : RocketSite.cells(level.index())) {
                assertTrue(cell.x() >= -12 && cell.x() < 12 && cell.z() >= -12 && cell.z() < 18, "level " + level.index() + " " + cell);
            }
            assertEquals(ElevatorLayout.itemPorts(0), ElevatorLayout.itemPorts(level.index()), "the docks of level " + level.index());
        }
    }
}
