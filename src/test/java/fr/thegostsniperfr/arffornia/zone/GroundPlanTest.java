package fr.thegostsniperfr.arffornia.zone;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroundPlanTest {
    private static final int SIZE = 20;
    private static final int MARGIN = 6;

    private static int[][] disc(int y) {
        int[][] surface = new int[SIZE][SIZE];
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                surface[z][x] = Math.hypot(x - 9.5, z - 9.5) <= 7 ? y : GroundPlan.OUTSIDE;
            }
        }
        return surface;
    }

    private static int[] flat(int y) {
        int[] terrain = new int[(SIZE + 2 * MARGIN) * (SIZE + 2 * MARGIN)];
        Arrays.fill(terrain, y);
        return terrain;
    }

    @Test
    void ringStaysBetweenBuildAndTerrain_WhenTerrainIsLower() {
        GroundPlan plan = GroundPlan.of(disc(70), MARGIN, flat(60));

        for (int j = 0; j < plan.depth(); j++) {
            for (int i = 0; i < plan.width(); i++) {
                if (plan.ring(i, j)) {
                    assertTrue(plan.ground(i, j) >= 60 && plan.ground(i, j) <= 70, "column " + i + "," + j + " at " + plan.ground(i, j));
                }
            }
        }
    }

    @Test
    void columnNextToTheFootprintMeetsTheBuildEdge() {
        GroundPlan plan = GroundPlan.of(disc(70), MARGIN, flat(60));
        int i = MARGIN + 10;
        int j = MARGIN + 10 + 7;

        assertFalse(plan.footprint(i, j));
        assertTrue(plan.ground(i, j) >= 69, "ground " + plan.ground(i, j));
    }

    @Test
    void terrainBeyondTheRingIsLeftAlone() {
        GroundPlan plan = GroundPlan.of(disc(70), MARGIN, flat(80));

        assertFalse(plan.ring(0, 0));
        assertEquals(80, plan.ground(0, 0));
    }

    @Test
    void footprintKeepsItsOwnGround_WhenTerrainIsHigher() {
        GroundPlan plan = GroundPlan.of(disc(70), MARGIN, flat(85));

        assertEquals(70, plan.ground(MARGIN + 10, MARGIN + 10));
    }

    @Test
    void cutIntoAHillsideReadsAsRock() {
        GroundPlan plan = GroundPlan.of(disc(70), 3, flatFor(3, 90));
        int i = 3 + 10;
        int j = 3 + 10 + 8;

        assertTrue(plan.steepness(i, j) >= GroundPlan.CLIFF);
    }

    private static int[] flatFor(int margin, int y) {
        int[] terrain = new int[(SIZE + 2 * margin) * (SIZE + 2 * margin)];
        Arrays.fill(terrain, y);
        return terrain;
    }
}
