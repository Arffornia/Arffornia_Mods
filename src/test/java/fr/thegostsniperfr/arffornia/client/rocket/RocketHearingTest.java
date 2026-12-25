package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.Cue;
import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.From;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.DoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whole flights played tick after tick to a listener, for the three sizes. */
class RocketHearingTest {
    private static final double TICK = 0.05, NEAR = 20, FAR = 150;

    private record Played(double at, Cue cue) {
        double late() {
            return at - cue.at();
        }
    }

    private static final class Flight {
        final RocketView site = new RocketView(BlockPos.ZERO, Direction.NORTH);
        final RocketShow.Size size;
        final List<Played> played = new ArrayList<>();
        boolean isGuided;

        Flight(RocketShow.Size size) {
            this.size = size;
        }

        RocketMotion.Timing timing() {
            return size.grade().at(RocketSite.LAST_LEVEL);
        }

        /** @param where how many blocks in front of the pad the listener is at each moment */
        Flight play(double from, double to, DoubleFunction<Double> where) {
            for (double seconds = from; seconds < to; seconds += TICK) {
                site.moment(RocketShow.held(size, RocketSite.LAST_LEVEL, seconds), 0);
                Vec3 listener = site.toWorld(0, 2, where.apply(seconds));
                for (Cue cue : site.hearing.listen(site, listener, isGuided)) {
                    played.add(new Played(seconds, cue));
                }
            }
            return this;
        }

        Flight whole(double distance) {
            return play(-1, timing().end, seconds -> distance);
        }
    }

    private static void assertEachOnce(Flight flight, List<Cue> expected) {
        List<Cue> heard = flight.played.stream().map(Played::cue).toList();
        assertEquals(new HashSet<>(expected), new HashSet<>(heard));
        assertEquals(expected.size(), heard.size(), "a sound was played twice");
    }

    @ParameterizedTest
    @EnumSource(RocketShow.Size.class)
    void atTheFootOfTheTower_everySoundOfTheGround_isOnTime(RocketShow.Size size) {
        Flight flight = new Flight(size).whole(NEAR);

        assertEachOnce(flight, RocketCues.of(flight.timing()));
        for (Played played : flight.played) {
            if (played.cue().from() == From.PAD || played.cue().from() == From.TOWER) {
                assertTrue(played.late() < 0.2, size + ": " + played);
            }
            assertTrue(played.late() > -TICK && played.late() < 6, size + ": " + played);
        }
    }

    @ParameterizedTest
    @EnumSource(RocketShow.Size.class)
    void inTheGuidedView_everySound_goesWithThePicture_howeverFarTheCameraIs(RocketShow.Size size) {
        Flight flight = new Flight(size);
        flight.isGuided = true;
        flight.whole(FAR);

        assertEachOnce(flight, RocketCues.of(flight.timing()));
        flight.played.forEach(played -> assertTrue(Math.abs(played.late()) < 2 * TICK, size + ": " + played));
    }

    @ParameterizedTest
    @EnumSource(RocketShow.Size.class)
    void farAway_thePictureComesFirst(RocketShow.Size size) {
        Flight flight = new Flight(size).whole(FAR);

        assertEachOnce(flight, RocketCues.of(flight.timing()));
        double expected = (FAR - RocketHearing.AT_ONCE) / RocketHearing.SPEED;
        Played ignition = flight.played.stream().filter(played -> played.cue().sound() == ArfSound.IGNITION).findFirst().orElseThrow();
        assertEquals(expected, ignition.late(), 0.15, size.toString());
    }

    @Test
    void theBoosters_comeBackOneAfterTheOther() {
        Flight flight = new Flight(RocketShow.Size.STAGE).whole(NEAR);
        double from = flight.timing().boostersCaught - RocketMotion.WARM - 1, to = flight.timing().boostersCaught + 1;

        for (ArfSound sound : List.of(ArfSound.SONIC_KNOCK, ArfSound.RELIGHT, ArfSound.METAL_CATCH)) {
            List<Double> heard = flight.played.stream().filter(played -> played.cue().sound() == sound && played.cue().at() > from && played.cue().at() < to).map(Played::at).toList();
            assertEquals(2, heard.size(), sound.toString());
            assertEquals(0.45, heard.get(1) - heard.get(0), 0.16, sound.toString());
        }
    }

    @Test
    void whoeverRunsAwayAndComesBack_hearsEverySoundOnce() {
        Flight flight = new Flight(RocketShow.Size.STAGE);
        flight.play(-1, flight.timing().end, seconds -> 85 + 65 * Math.sin(seconds / 4));

        assertEachOnce(flight, RocketCues.of(flight.timing()));
    }

    @Test
    void whoeverJoinsLate_hearsOnlyWhatIsStillToCome() {
        Flight flight = new Flight(RocketShow.Size.STAGE);
        double joins = flight.timing().boostersCaught - 5;
        flight.play(joins, flight.timing().end, seconds -> NEAR);

        assertEachOnce(flight, RocketCues.of(flight.timing()).stream().filter(cue -> cue.at() > joins).toList());
    }

    @Test
    void aSecondFlight_isHeardLikeTheFirst() {
        Flight flight = new Flight(RocketShow.Size.ORDINARY).whole(NEAR);
        int first = flight.played.size();
        flight.whole(NEAR);

        assertEquals(2 * first, flight.played.size());
    }

    @Test
    void aFlightThatTurnsOutBigger_doesNotSoundItsHornTwice() {
        Flight flight = new Flight(RocketShow.Size.ORDINARY).play(-1, 0.5, seconds -> NEAR);
        flight.site.moment(RocketShow.held(RocketShow.Size.STAGE, RocketSite.LAST_LEVEL, 0.55), 0);

        assertEquals(1, flight.played.stream().filter(played -> played.cue().sound() == ArfSound.HORN).count());
        assertTrue(flight.site.hearing.listen(flight.site, flight.site.toWorld(0, 2, NEAR), false).stream().noneMatch(cue -> cue.sound() == ArfSound.HORN));
    }

    @Test
    void theEnginesRoar_isMostlyTheNearOneAtTheFoot_andTheFarOneFromAfar() {
        assertTrue(roar(ArfSound.ROAR_NEAR, 30) > 0.9 && roar(ArfSound.ROAR_FAR, 30) < 0.1);
        assertTrue(roar(ArfSound.ROAR_NEAR, FAR) == 0 && roar(ArfSound.ROAR_FAR, FAR) > 0.9);
    }

    private static float roar(ArfSound sound, double distance) {
        Flight flight = new Flight(RocketShow.Size.STAGE);
        flight.isGuided = true;
        flight.play(flight.timing().liftoff, flight.timing().liftoff + 0.1, seconds -> distance);
        return RocketCues.LOOPS.stream().filter(loop -> loop.sound() == sound && loop.from() == From.SHIP).findFirst().orElseThrow()
                .volume().at(flight.site.timing, flight.site.hearing.of(From.SHIP));
    }

    @Test
    void theTanks_fillInTheBackground_afterTheFirstSeconds() {
        Flight flight = new Flight(RocketShow.Size.STAGE);
        double refuel = flight.timing().refuel();

        assertTrue(pumps(flight, refuel + 2) > 0.8);
        assertTrue(pumps(flight, refuel + 20) < 0.4);
    }

    private static float pumps(Flight flight, double seconds) {
        flight.play(seconds, seconds + TICK / 2, at -> NEAR);
        return RocketCues.LOOPS.stream().filter(loop -> loop.sound() == ArfSound.PUMP_LOOP).findFirst().orElseThrow()
                .volume().at(flight.site.timing, flight.site.hearing.of(From.PAD));
    }
}
