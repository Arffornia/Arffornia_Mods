package fr.thegostsniperfr.arffornia.launch;

import fr.thegostsniperfr.arffornia.launch.LaunchLedger.Event;
import fr.thegostsniperfr.arffornia.launch.LaunchLedger.Launch;
import fr.thegostsniperfr.arffornia.launch.LaunchLedger.Step;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchLedgerTest {
    private static final int COUNTDOWN = 600;
    private static final int SPACING = 6000;

    private static Launch launch(long progression, String key) {
        return new Launch(progression, key, Optional.of(key), 0, Optional.of("team " + progression));
    }

    private static Step tick(LaunchLedger ledger, long now, Long... present) {
        return ledger.tick(now, COUNTDOWN, SPACING, List.of(present)::contains);
    }

    private static LaunchLedger restarted(LaunchLedger ledger) {
        return LaunchLedger.load(ledger.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);
    }

    @Test
    void aLaunchIsAnnouncedThenPlayedOnceAtTheEndOfTheCountdown() {
        LaunchLedger ledger = new LaunchLedger();
        Launch launch = launch(1, "a");
        ledger.offer(launch);

        assertEquals(new Step(Event.ANNOUNCE, List.of(launch)), tick(ledger, 0, 1L));
        assertEquals(Event.NONE, tick(ledger, 599, 1L).event());
        assertEquals(new Step(Event.LAUNCH, List.of(launch)), tick(ledger, 600, 1L));
        assertEquals(Event.NONE, tick(ledger, 20_000, 1L).event());
    }

    @Test
    void theSameProgressIsNeverOfferedTwiceEvenAfterARestart() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));
        boolean whileWaiting = ledger.offer(launch(1, "a"));
        tick(ledger, 0, 1L);
        tick(ledger, 600, 1L);

        assertFalse(whileWaiting);
        assertFalse(ledger.offer(launch(1, "a")));
        assertFalse(restarted(ledger).offer(launch(1, "a")));
    }

    @Test
    void anAbsentTeamKeepsItsLaunchUntilItComesBack() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));

        assertEquals(Event.NONE, tick(ledger, 0, 2L).event());
        assertEquals(Event.ANNOUNCE, tick(ledger, 50_000, 1L).event());
    }

    @Test
    void aTeamThatLeavesDuringTheCountdownWaitsForAnotherOne() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));
        tick(ledger, 0, 1L);

        assertEquals(Event.NONE, tick(ledger, 600).event());
        assertEquals(1, ledger.waiting().size());
        assertEquals(Event.ANNOUNCE, tick(ledger, 700, 1L).event());
    }

    @Test
    void aRestartDuringTheCountdownStartsItAgain() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));
        tick(ledger, 0, 1L);

        LaunchLedger after = restarted(ledger);

        assertEquals(Event.ANNOUNCE, tick(after, 300, 1L).event());
        assertEquals(Event.LAUNCH, tick(after, 900, 1L).event());
    }

    @Test
    void teamsThatFinishTogetherShareOneLaunch() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));
        tick(ledger, 0, 1L, 2L);
        ledger.offer(launch(2, "b"));

        Step step = tick(ledger, 600, 1L, 2L);

        assertEquals(List.of(launch(1, "a"), launch(2, "b")), step.launches());
    }

    @Test
    void launchesKeepTheirSpacingAcrossARestart() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));
        tick(ledger, 0, 1L);
        tick(ledger, 600, 1L);
        ledger.offer(launch(1, "b"));

        LaunchLedger after = restarted(ledger);

        assertEquals(Event.NONE, tick(after, 600 + SPACING - COUNTDOWN - 1, 1L).event());
        assertEquals(Event.ANNOUNCE, tick(after, 600 + SPACING - COUNTDOWN, 1L).event());
        assertEquals(Event.LAUNCH, tick(after, 600 + SPACING, 1L).event());
    }

    @Test
    void progressTakenBackBeforeItsLaunchCanBeMadeAgain() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));

        ledger.cancel(1, "a");

        assertTrue(ledger.waiting().isEmpty());
        assertTrue(ledger.offer(launch(1, "a")));
    }

    @Test
    void aResetProgressionLaunchesAgainAndLeavesTheOthersAlone() {
        LaunchLedger ledger = new LaunchLedger();
        ledger.offer(launch(1, "a"));
        ledger.offer(launch(12, "a"));
        tick(ledger, 0, 1L, 12L);
        tick(ledger, 600, 1L, 12L);

        ledger.forget(1);

        assertTrue(ledger.offer(launch(1, "a")));
        assertFalse(ledger.offer(launch(12, "a")));
    }
}
