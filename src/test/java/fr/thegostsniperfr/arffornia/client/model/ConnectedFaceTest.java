package fr.thegostsniperfr.arffornia.client.model;

import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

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
    void aNeighbourCoveredInFrontDoesNotJoin(Direction face) {
        Vec3i beside = ConnectedFace.right(face).getNormal();

        assertEquals(0, ConnectedFace.key(face, beside::equals, beside::equals));
        assertNotEquals(0, ConnectedFace.key(face, beside::equals, offset -> false));
    }

    @ParameterizedTest
    @EnumSource(Direction.class)
    void aCoveredFaceKeepsTheFirstKey(Direction face) {
        assertEquals(0, ConnectedFace.key(face, offset -> true, Vec3i.ZERO::equals));
    }

    @ParameterizedTest
    @EnumSource(Direction.class)
    void eachQuarterReadsOnlyItsOwnDiagonal(Direction face) {
        Direction right = ConnectedFace.right(face);
        Direction down = ConnectedFace.down(face);
        for (int quarter = 0; quarter < ConnectedFace.QUARTERS; quarter++) {
            Vec3i missing = (quarter % 2 == 1 ? right : right.getOpposite()).getNormal()
                    .offset((quarter >= 2 ? down : down.getOpposite()).getNormal());
            int[] expected = {ConnectedFace.FULL, ConnectedFace.FULL, ConnectedFace.FULL, ConnectedFace.FULL};
            expected[quarter] = ConnectedFace.INNER;

            int key = ConnectedFace.key(face, offset -> !offset.equals(missing));

            for (int i = 0; i < expected.length; i++) {
                assertEquals(expected[i], ConnectedFace.tileOf(key, i), "quarter " + i + " without diagonal " + quarter);
            }
        }
    }

    /** The texture frame of a block model face starts at vertex 0 of vanilla's FaceInfo, goes down to 1 and right to 3. */
    @ParameterizedTest
    @EnumSource(Direction.class)
    void faceAxesFollowTheVanillaVertexOrder(Direction face) {
        FaceInfo info = FaceInfo.fromFacing(face);

        assertEquals(ConnectedFace.down(face), edge(info, 0, 1));
        assertEquals(ConnectedFace.right(face), edge(info, 0, 3));
    }

    private static Direction edge(FaceInfo info, int from, int to) {
        FaceInfo.VertexInfo a = info.getVertexInfo(from);
        FaceInfo.VertexInfo b = info.getVertexInfo(to);
        if (a.xFace != b.xFace) {
            return Direction.from3DDataValue(b.xFace);
        }
        return Direction.from3DDataValue(a.yFace != b.yFace ? b.yFace : b.zFace);
    }
}
