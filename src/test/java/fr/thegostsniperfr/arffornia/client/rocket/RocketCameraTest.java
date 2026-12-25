package fr.thegostsniperfr.arffornia.client.rocket;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketCameraTest {
    @ParameterizedTest
    @ValueSource(strings = {"minecraft:experience_bar", "minecraft:experience_level", "appleskin:exhaustion_level", "appleskin:saturation_level",
            "appleskin:hunger_restored", "appleskin:health_restored", "farmersdelight:nourishment", "farmersdelight:comfort"})
    void hidesThePlayersGaugesOnlyWhileTheGuidedViewIsOn(String layer) {
        assertTrue(RocketCamera.hides(ResourceLocation.parse(layer), true));
        assertFalse(RocketCamera.hides(ResourceLocation.parse(layer), false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"minecraft:chat", "minecraft:boss_overlay", "arffornia:rocket_camera", "arffornia:stage_title"})
    void leavesTheOtherLayersInTheGuidedView(String layer) {
        assertFalse(RocketCamera.hides(ResourceLocation.parse(layer), true));
    }
}
