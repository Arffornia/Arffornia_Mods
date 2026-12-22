package fr.thegostsniperfr.arffornia.client.model;

import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ConnectedFaceTest {
    private static int[] tiles(Direction face, Set<Vec3i> joined) {
        int key = ConnectedFace.key(face, joined::contains);
        int[] tiles = new int[ConnectedFace.QUARTERS];
        for (int quarter = 0; quarter < tiles.length; quarter++) {
            tiles[quarter] = ConnectedFace.tileOf(key, quarter);
        }
        return tiles;
    }

    @ParameterizedTest
    @EnumSource(Direction.class)
    void aLoneBlockKeepsItsWholeFrame(Direction face) {
        assertEquals(0, ConnectedFace.key(face, offset -> false));
    }

    @ParameterizedTest
    @EnumSource(Direction.class)
    void aBlockInsideAWallHasNoFrame(Direction face) {
        assertEquals(ConnectedFace.KEYS - 1, ConnectedFace.key(face, offset -> true));
    }

    @Test
    void aNeighbourOnTheRightOpensOnlyTheRightEdge() {
        assertArrayEquals(new int[]{ConnectedFace.SINGLE, ConnectedFace.HORIZONTAL, ConnectedFace.SINGLE, ConnectedFace.HORIZONTAL},
                tiles(Direction.NORTH, Set.of(new Vec3i(-1, 0, 0))));
    }

    @Test
    void aNeighbourAboveOpensOnlyTheTopEdge() {
        assertArrayEquals(new int[]{ConnectedFace.VERTICAL, ConnectedFace.VERTICAL, ConnectedFace.SINGLE, ConnectedFace.SINGLE},
                tiles(Direction.EAST, Set.of(new Vec3i(0, 1, 0))));
    }

    @Test
    void aMissingDiagonalKeepsAnInnerCorner() {
        assertArrayEquals(new int[]{ConnectedFace.VERTICAL, ConnectedFace.INNER, ConnectedFace.SINGLE, ConnectedFace.HORIZONTAL},
                tiles(Direction.SOUTH, Set.of(new Vec3i(1, 0, 0), new Vec3i(0, 1, 0))));
    }

    @ParameterizedTest
    @EnumSource(Direction.class)
    void faceAxesFollowTheBlockModelUvFrame(Direction face) {
        Vec3i outward = ConnectedFace.down(face).getNormal().cross(ConnectedFace.right(face).getNormal());

        assertEquals(face.getNormal(), outward);
    }
}
