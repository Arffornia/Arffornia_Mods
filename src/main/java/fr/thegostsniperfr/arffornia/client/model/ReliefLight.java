package fr.thegostsniperfr.arffornia.client.model;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;

/**
 * The game lights a quad from the block its own direction points at. The inner walls of a relief point at the block
 * beside, so next to a solid neighbour they would turn black. They are lit as the face they belong to instead, and
 * their own directional shade goes into the vertex colour. That shade is the Overworld's: in the Nether, where the game
 * shades the top and bottom alike, walls facing down stay darker than vanilla's.
 */
final class ReliefLight {
    private static final int VERTEX_INTS = 8;
    private static final int COLOR = 3;

    private ReliefLight() {
    }

    static BakedQuad litAs(BakedQuad quad, Direction side) {
        if (quad.getDirection() == side) {
            return quad;
        }
        int[] vertices = quad.getVertices().clone();
        float factor = quad.isShade() ? shade(quad.getDirection()) : 1;
        for (int i = COLOR; i < vertices.length; i += VERTEX_INTS) {
            vertices[i] = scale(vertices[i], factor);
        }
        return new BakedQuad(vertices, quad.getTintIndex(), side, quad.getSprite(), false, quad.hasAmbientOcclusion());
    }

    static int scale(int abgr, float factor) {
        int scaled = abgr & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            scaled |= Math.round((abgr >> shift & 0xFF) * factor) << shift;
        }
        return scaled;
    }

    private static float shade(Direction direction) {
        return switch (direction) {
            case UP -> 1;
            case NORTH, SOUTH -> 0.8F;
            case WEST, EAST -> 0.6F;
            case DOWN -> 0.5F;
        };
    }
}
