package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FrontShapeTest {
    @ParameterizedTest
    @EnumSource(Direction.class)
    void stopsShortOfTheBlockOnTheFrontOnly(Direction front) {
        AABB cube = new AABB(0, 0, 0, 1, 1, 1);

        AABB shape = FrontShape.of(front).bounds();

        assertEquals(cube.contract(front.getStepX() / 32.0, front.getStepY() / 32.0, front.getStepZ() / 32.0), shape);
    }

    @ParameterizedTest
    @EnumSource(Direction.class)
    void isNeverAFullCubeSoTheGameLightsTheMechanismFromOutside(Direction front) {
        assertFalse(Block.isShapeFullBlock(FrontShape.of(front)));
    }
}
