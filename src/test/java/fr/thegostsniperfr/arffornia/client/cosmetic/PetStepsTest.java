package fr.thegostsniperfr.arffornia.client.cosmetic;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetStepsTest {
    private static final PetSteps.Ground FLAT = (x, y, z) -> 0;
    private static final Vec3 HOME = Vec3.ZERO;

    private final PetSteps pet = new PetSteps();

    private double distanceTo(Vec3 owner) {
        return pet.position(1).subtract(owner).horizontalDistance();
    }

    private Vec3 walk(double blocksPerTick, int ticks, PetSteps.Ground ground) {
        Vec3 owner = HOME;
        for (int tick = 0; tick < ticks; tick++) {
            owner = owner.add(0, 0, blocksPerTick);
            pet.tick(owner, 0, ground);
        }
        return owner;
    }

    @Test
    void appearsBesideItsOwnerAndStaysStill() {
        pet.tick(HOME, 0, FLAT);
        Vec3 first = pet.position(1);

        walk(0, 100, FLAT);

        assertTrue(pet.isOut());
        assertEquals(first, pet.position(1));
        assertEquals(PetSteps.STOP, distanceTo(HOME), 1e-6);
        assertEquals(0, pet.speed());
    }

    @Test
    void keepsUpWithASprintingOwnerWithoutJumping() {
        pet.tick(HOME, 0, FLAT);
        double longestStep = 0;
        Vec3 owner = HOME;
        for (int tick = 0; tick < 200; tick++) {
            owner = owner.add(0, 0, 0.281);
            pet.tick(owner, 0, FLAT);
            longestStep = Math.max(longestStep, pet.position(1).distanceTo(pet.position(0)));
        }

        assertTrue(distanceTo(owner) < 4, "left " + distanceTo(owner) + " behind");
        assertTrue(longestStep < 0.61, "a step of " + longestStep);
    }

    @Test
    void stopsShortOfAnOwnerWhoStops() {
        pet.tick(HOME, 0, FLAT);
        Vec3 owner = walk(0.216, 60, FLAT);
        for (int tick = 0; tick < 60; tick++) {
            pet.tick(owner, 0, FLAT);
        }

        assertEquals(0, pet.speed());
        assertTrue(distanceTo(owner) > 1.2 && distanceTo(owner) <= PetSteps.START, "stands at " + distanceTo(owner));
    }

    @Test
    void comesBackBesideAnOwnerWhoTeleports() {
        pet.tick(HOME, 0, FLAT);
        Vec3 far = new Vec3(500, 0, 500);

        pet.tick(far, 0, FLAT);

        assertEquals(PetSteps.STOP, distanceTo(far), 1e-6);
        assertEquals(pet.position(0), pet.position(1), "no line drawn across the world");
    }

    @Test
    void climbsAStep() {
        pet.tick(HOME, 0, FLAT);

        walk(0.2, 60, (x, y, z) -> z > 3 ? 1 : 0);

        assertEquals(1, pet.position(1).y, 1e-6);
    }

    @Test
    void appearsBesideAnOwnerBehindAWallItCannotCross() {
        pet.tick(HOME, 0, FLAT);
        PetSteps.Ground wall = (x, y, z) -> z > 1 && z < 2 ? Double.NaN : 0;

        Vec3 owner = walk(0.2, 50, FLAT);
        PetSteps blocked = new PetSteps();
        blocked.tick(HOME, 0, wall);
        for (int tick = 0; tick < 120; tick++) {
            blocked.tick(new Vec3(0, 0, 6), 0, wall);
        }

        assertTrue(owner.z > 9);
        assertTrue(blocked.position(1).z > 2, "still behind the wall at " + blocked.position(1));
    }

    @Test
    void isNotShownOverAVoidNorWhilePutAway() {
        pet.tick(HOME, 0, (x, y, z) -> Double.NaN);
        assertFalse(pet.isOut());

        pet.tick(HOME, 0, FLAT);
        assertTrue(pet.isOut());

        pet.putAway();
        assertFalse(pet.isOut());
    }
}
