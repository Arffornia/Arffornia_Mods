package fr.thegostsniperfr.arffornia.client.model;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

class ReliefLightTest {
    private static BakedQuad white(Direction direction) {
        int[] vertices = new int[32];
        Arrays.fill(vertices, -1);
        return new BakedQuad(vertices, -1, direction, null, true);
    }

    @Test
    void aQuadOnItsOwnSideIsUntouched() {
        BakedQuad quad = white(Direction.NORTH);

        assertSame(quad, ReliefLight.litAs(quad, Direction.NORTH));
    }

    @Test
    void aWallIsLitFromTheSideItBelongsTo() {
        assertEquals(Direction.NORTH, ReliefLight.litAs(white(Direction.EAST), Direction.NORTH).getDirection());
    }

    @Test
    void aWallCarriesItsOwnShadeInTheVertexColour() {
        BakedQuad wall = ReliefLight.litAs(white(Direction.EAST), Direction.NORTH);

        assertFalse(wall.isShade());
        assertEquals(0xFF999999, wall.getVertices()[27]);
    }

    @Test
    void aWallAuthoredWithoutShadeStaysAtFullColour() {
        BakedQuad unshaded = new BakedQuad(white(Direction.EAST).getVertices(), -1, Direction.EAST, null, false);

        assertEquals(-1, ReliefLight.litAs(unshaded, Direction.NORTH).getVertices()[3]);
    }
}
