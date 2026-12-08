package fr.thegostsniperfr.arffornia.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrailPathTest {
    private static final TrailPath.Grid FLAT = (x, y, z) -> y == 0;

    @Test
    void find_walksAroundAWall_toTheTarget() {
        // Arrange
        TrailPath.Grid walled = (x, y, z) -> y == 0 && !(x == 5 && z >= -5 && z <= 5);

        // Act
        List<TrailPath.Point> path = TrailPath.find(walled, 0, 0, 0, 10, 0, 0, 11, 1, 1, 1.3, 32);

        // Assert
        assertTrue(path.stream().noneMatch(p -> Math.floor(p.x()) == 5 && Math.abs(Math.floor(p.z())) <= 5), "the path crosses the wall");
    }

    @Test
    void find_endsNextToTheTarget_notInsideIt() {
        // Act
        List<TrailPath.Point> path = TrailPath.find(FLAT, 0, 0, 0, 6, 0, 0, 7, 1, 1, 1.3, 32);

        // Assert
        assertEquals(5.5, path.getLast().x(), 1e-9);
    }

    @Test
    void find_returnsNothing_whenTheTargetIsOutOfReach() {
        // Arrange
        TrailPath.Grid island = (x, y, z) -> y == 0 && Math.abs(x) < 3 && Math.abs(z) < 3;

        // Act
        List<TrailPath.Point> path = TrailPath.find(island, 0, 0, 0, 20, 0, 0, 21, 1, 1, 1.3, 32);

        // Assert
        assertTrue(path.isEmpty());
    }

    @Test
    void find_climbsOneBlockSteps() {
        // Arrange
        TrailPath.Grid stairs = (x, y, z) -> z == 0 && y == Math.max(0, Math.min(3, x - 2));

        // Act
        List<TrailPath.Point> path = TrailPath.find(stairs, 0, 0, 0, 8, 3, 0, 9, 4, 1, 1.3, 32);

        // Assert
        assertEquals(3, path.getLast().y(), 1e-9);
    }

    @Test
    void motes_fadeInNearThePlayer_andStayWithinThePath() {
        // Act
        List<TrailPath.Mote> motes = TrailPath.motes(12, 0, 1.6, 2.6, 22);

        // Assert
        assertTrue(motes.getFirst().alpha() < 0.1f && motes.stream().allMatch(m -> m.s() >= 1 && m.s() <= 11.4));
    }

    @Test
    void motes_driftTowardTheTarget_overTime() {
        // Act
        double first = TrailPath.motes(12, 0, 1.6, 2.6, 22).getFirst().s();
        double later = TrailPath.motes(12, 0.2, 1.6, 2.6, 22).getFirst().s();

        // Assert
        assertTrue(later > first);
    }

    @Test
    void motes_areNone_whenThePlayerIsAtTheTarget() {
        // Act
        List<TrailPath.Mote> motes = TrailPath.motes(1.2, 3, 1.6, 2.6, 22);

        // Assert
        assertTrue(motes.isEmpty());
    }

    @Test
    void at_interpolatesAlongTheSegments() {
        // Arrange
        List<TrailPath.Point> path = List.of(new TrailPath.Point(0, 0, 0), new TrailPath.Point(2, 0, 0), new TrailPath.Point(2, 0, 2));

        // Act
        TrailPath.Point point = TrailPath.at(path, 3);

        // Assert
        assertEquals(new TrailPath.Point(2, 0, 1), point);
    }
}
