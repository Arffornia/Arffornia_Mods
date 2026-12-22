package fr.thegostsniperfr.arffornia.client.model;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void aWallKeepsItsDarkerShadeInTheVertexColour() {
        int[] vertices = ReliefLight.litAs(white(Direction.EAST), Direction.NORTH).getVertices();

        assertEquals(0xFFBFBFBF, vertices[27]);
    }

    @Test
    void aWallNeverGetsBrighterThanItsTexture() {
        assertEquals(-1, ReliefLight.litAs(white(Direction.UP), Direction.NORTH).getVertices()[3]);
    }
}
