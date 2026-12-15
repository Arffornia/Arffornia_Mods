package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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
    void theCellsFillTheModelsBoxOfNineteenByNineteenByFiftyFive() {
        List<BlockPos> cells = ElevatorLayout.all().stream().map(ElevatorLayout.Cell::local).toList();

        assertEquals(List.of(-9, 9, 0, 54, 0, 18), List.of(
                cells.stream().mapToInt(BlockPos::getX).min().orElseThrow(), cells.stream().mapToInt(BlockPos::getX).max().orElseThrow(),
                cells.stream().mapToInt(BlockPos::getY).min().orElseThrow(), cells.stream().mapToInt(BlockPos::getY).max().orElseThrow(),
                cells.stream().mapToInt(BlockPos::getZ).min().orElseThrow(), cells.stream().mapToInt(BlockPos::getZ).max().orElseThrow()));
    }

    @Test
    void theFootPadsStandInTheFourCornersWithTheFoundation() {
        Map<BlockPos, PartLook> foundation = looks(ElevatorPhases.FOUNDATION);

        for (BlockPos corner : List.of(new BlockPos(-9, 0, 0), new BlockPos(9, 0, 0), new BlockPos(-9, 0, 18), new BlockPos(9, 0, 18))) {
            assertEquals(PartLook.IRON, foundation.get(corner), "foot pad at " + corner);
        }
    }

    @Test
    void theSpireTopsTheCrownAtFiftyFourAboveTheMast() {
        Map<BlockPos, PartLook> crown = looks(ElevatorPhases.CROWN);

        assertEquals(PartLook.ROD, crown.get(new BlockPos(0, ElevatorLayout.HEIGHT - 1, ElevatorLayout.CENTRE_Z)));
    }

    @Test
    void eachPhaseKeepsToItsHeightsDeckToSixteenMastToFiftyTwo() {
        IntSummaryStatistics foundation = heights(ElevatorPhases.FOUNDATION);
        IntSummaryStatistics tower = heights(ElevatorPhases.TOWER);
        IntSummaryStatistics crown = heights(ElevatorPhases.CROWN);

        assertEquals(List.of(0, 16, 16, 51, 51, 54), List.of(foundation.getMin(), foundation.getMax(), tower.getMin(), tower.getMax(),
                crown.getMin(), crown.getMax()));
    }

    @Test
    void thePortsAreOnTheSideFacesAtGroundLevelInTheMiddle() {
        Map<BlockPos, PartLook> foundation = looks(ElevatorPhases.FOUNDATION);

        assertEquals(new BlockPos(9, 0, ElevatorLayout.CENTRE_Z), ElevatorLayout.CAPSULE_PORT);
        assertEquals(new BlockPos(-9, 0, ElevatorLayout.CENTRE_Z), ElevatorLayout.NOYAU_PORT);
        assertEquals(PartLook.PORT, foundation.get(ElevatorLayout.CAPSULE_PORT));
        assertEquals(PartLook.PORT, foundation.get(ElevatorLayout.NOYAU_PORT));
    }

    @Test
    void theCapsulePortIsOnTheWestFaceAsInTheModelWhenTheFrontFacesSouth() {
        BlockPos controller = BlockPos.ZERO;

        BlockPos port = ElevatorLayout.toWorld(controller, Direction.SOUTH, ElevatorLayout.CAPSULE_PORT);

        assertEquals(new BlockPos(-ElevatorLayout.HALF_WIDTH, 0, -ElevatorLayout.CENTRE_Z), port);
    }

    private static Map<BlockPos, PartLook> looks(int phase) {
        return ElevatorLayout.cells(phase).stream().collect(Collectors.toMap(ElevatorLayout.Cell::local, ElevatorLayout.Cell::look));
    }

    private static IntSummaryStatistics heights(int phase) {
        return ElevatorLayout.cells(phase).stream().mapToInt(cell -> cell.local().getY()).summaryStatistics();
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
