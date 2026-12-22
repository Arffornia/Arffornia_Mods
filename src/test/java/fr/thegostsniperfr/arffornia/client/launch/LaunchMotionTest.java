package fr.thegostsniperfr.arffornia.client.launch;

import fr.thegostsniperfr.arffornia.launch.LaunchLook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchMotionTest {
    @Test
    void theClimbNeverGoesDownAndStopsAtTheTop() {
        double last = -1;
        for (double t = 0; t <= 20; t += 0.05) {
            double height = LaunchMotion.height(t);
            assertTrue(height >= last, "at " + t);
            last = height;
        }
        assertEquals(LaunchMotion.TOP, last, 1.0E-6);
    }

    @Test
    void theCableReachesTheGroundIsHeldThenWoundUp() {
        assertEquals(LaunchMotion.TOP, LaunchMotion.cableFoot(0), 1.0E-6);
        assertEquals(0, LaunchMotion.cableFoot(LaunchMotion.CABLE_DOWN_SECONDS), 1.0E-6);
        assertEquals(0, LaunchMotion.cableFoot(LaunchMotion.CABLE_UP_FROM), 1.0E-6);
        assertEquals(LaunchMotion.TOP, LaunchMotion.cableFoot(LaunchMotion.CABLE_SECONDS), 1.0E-6);
    }

    @Test
    void everyContainerIsAtTheTopBeforeTheCableIsWoundUpPastIt() {
        for (double t = LaunchMotion.CABLE_UP_FROM; t <= LaunchMotion.CABLE_SECONDS; t += 0.05) {
            for (int i = 0; i < CableLook.CONTAINERS.length; i++) {
                double height = LaunchMotion.cabinHeight(t, i);
                assertTrue(height >= LaunchMotion.cableFoot(t), "container " + i + " hangs from the cable at " + t);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(LaunchLook.class)
    void everyLookLastsAtLeastAsLongAsItsClimb(LaunchLook look) {
        assertTrue(LaunchMotion.lifeSeconds(look) >= LaunchMotion.RISE_SECONDS);
    }
}
