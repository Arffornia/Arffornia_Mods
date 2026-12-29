package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.network.ClientboundFarLaunchPacket;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** No rocket may be left behind in a world the player quit. */
class FarLaunchesTest {
    private static final long LEVER = 1000;
    private static final Object WORLD = new Object(), OTHER_WORLD = new Object();

    private static void launch() {
        FarLaunches.add(new ClientboundFarLaunchPacket(BlockPos.ZERO, Direction.NORTH, RocketShow.at(RocketShow.Size.GOAL, 0, LEVER), TeamColour.ORANGE, "team"), WORLD);
    }

    @AfterEach
    void clear() {
        FarLaunches.clear();
    }

    @Test
    void aFlightStaysWhileThePlayerIsInItsWorld() {
        launch();

        FarLaunches.forget(WORLD, LEVER + 100);

        assertFalse(FarLaunches.isEmpty());
    }

    @Test
    void aFlightIsForgottenInAnotherWorld() {
        launch();

        FarLaunches.forget(OTHER_WORLD, LEVER + 100);

        assertTrue(FarLaunches.isEmpty());
    }

    @Test
    void aFlightIsForgottenOnceItIsOver() {
        launch();

        FarLaunches.forget(WORLD, LEVER + 20 * 120);

        assertTrue(FarLaunches.isEmpty());
    }

    @Test
    void aDisconnectForgetsEveryFlight() {
        launch();

        FarLaunches.clear();

        assertTrue(FarLaunches.isEmpty());
    }
}
