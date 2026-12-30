package fr.thegostsniperfr.arffornia.client.playthrough;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SightTest {
    private static final BlockPos PORT = BlockPos.ZERO;
    /** Where the robot stood for the tar port of the first line, beside the Smelter's wall: three blocks along it, one out. */
    private static final Vec3 BESIDE_THE_WALL = new Vec3(3.5, -0.38, -0.5);

    /** The port flush with the Smelter, which goes on beyond it toward the player. */
    private static Set<BlockPos> portInAWall() {
        Set<BlockPos> blocks = new HashSet<>();
        BlockPos.betweenClosed(1, -2, 0, 3, 1, 2).forEach(pos -> blocks.add(pos.immutable()));
        blocks.add(PORT);
        return blocks;
    }

    private static Sight.Ray through(Set<BlockPos> blocks) {
        return (from, to) -> {
            BlockHitResult nearest = BlockHitResult.miss(to, Direction.UP, BlockPos.containing(to));
            for (BlockPos pos : blocks) {
                BlockHitResult hit = AABB.clip(List.of(new AABB(BlockPos.ZERO)), from, to, pos);
                if (hit != null && hit.getLocation().distanceToSqr(from) < nearest.getLocation().distanceToSqr(from)) {
                    nearest = hit;
                }
            }
            return nearest;
        };
    }

    @Test
    void whereverAWalkEndsAnAimPointLandsTheCrosshairOnThePort() {
        Sight.Ray ray = through(portInAWall());

        for (double x = -0.35; x <= 0.35; x += 0.05) {
            for (double z = -0.35; z <= 0.35; z += 0.05) {
                Vec3 eye = BESIDE_THE_WALL.add(x, 0, z);
                Vec3 aim = Sight.aimPoint(ray, eye, PORT, null);
                if (aim != null) {
                    Vec3 crosshair = eye.add(aim.subtract(eye).normalize().scale(4.5));
                    assertEquals(PORT, ray.cast(eye, crosshair).getBlockPos(), "eye at " + eye);
                }
            }
        }
    }

    @Test
    void aFaceSeenAlmostEdgeOnIsNotASpotToAimFrom() {
        Vec3 againstTheWall = BESIDE_THE_WALL.add(0, 0, 0.4);

        assertNull(Sight.aimPoint(through(portInAWall()), againstTheWall, PORT, null));
    }

    @Test
    void aBlockInFrontOfThePlayerIsAimedAtOnTheFaceAskedFor() {
        Vec3 inFront = new Vec3(0.5, 1.2, -2);
        Sight.Ray ray = through(portInAWall());

        Vec3 aim = Sight.aimPoint(ray, inFront, PORT, Direction.UP);

        assertNotNull(aim);
        assertTrue(aim.y > 0.9, "on the top face: " + aim);
    }

    @Test
    void aSpotToPlaceAgainstAGivenSideStillSeesItOnceThePlayerSneaks() {
        BlockPos machine = BlockPos.ZERO;
        Set<BlockPos> blocks = Set.of(machine);
        Sight.Ray ray = through(blocks);

        int spots = 0;
        for (double distance = 1; distance <= 4.4; distance += 0.1) {
            Vec3 feet = new Vec3(0.5, 0, 0.5 - distance);
            if (Sight.canPlaceFrom(ray, blocks::contains, feet, machine.above(), Direction.DOWN)) {
                spots++;
                Vec3 sneaking = feet.add(0, Sight.SNEAKING_EYE_HEIGHT, 0);
                assertNotNull(Sight.aimPoint(ray, sneaking, machine, Direction.UP), "from " + distance + " blocks away");
            }
        }
        assertTrue(spots > 10, "spots found: " + spots);
    }
}
