package fr.thegostsniperfr.arffornia.client.multiblock;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineDetailTest {
    @ParameterizedTest
    @CsvSource({"0, 0", "32, 0", "33, 2", "64, 2", "65, 20", "500, 20"})
    void aMachineIsRedrawnLessOftenTheFartherItStands(double distance, int ticks) {
        assertEquals(ticks, MachineDetail.redrawTicks(distance * distance));
    }

    @ParameterizedTest
    @CsvSource({"2", "12", "32"})
    void aMachineIsDrawnAsFarAsTheChunksWhateverTheHeight(int renderDistanceChunks) {
        AABB machine = new AABB(0, 64, 0, 3, 68, 3);

        assertTrue(MachineDetail.isInView(machine, new Vec3(-renderDistanceChunks * 16, 300, 0), renderDistanceChunks));
    }

    @Test
    void aMachinePastTheChunksIsNotDrawn() {
        assertFalse(MachineDetail.isInView(new AABB(0, 64, 0, 3, 68, 3), new Vec3(-300, 64, 0), 12));
    }

    @ParameterizedTest
    @CsvSource({"0", "7", "-13"})
    void aLookLastsItsNumberOfTicks(int seed) {
        long looks = IntStream.range(0, 200).mapToLong(tick -> MachineDetail.look(tick, seed, 20)).distinct().count();

        assertEquals(seed % 20 == 0 ? 10 : 11, looks);
    }

    @Test
    void aFieldOfMachinesIsNotRedrawnInOneTick() {
        long redrawn = IntStream.range(0, 20).filter(seed -> MachineDetail.look(100, seed, 20) != MachineDetail.look(99, seed, 20)).count();

        assertEquals(1, redrawn);
    }
}
