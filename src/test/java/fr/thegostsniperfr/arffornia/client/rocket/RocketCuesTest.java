package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.Cue;
import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.From;
import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.Loop;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketCuesTest {
    private static final double NEAR = 20;

    private static RocketView at(RocketShow.Size size, int level, double seconds) {
        RocketView site = new RocketView(BlockPos.ZERO, Direction.NORTH);
        site.moment(RocketShow.held(size, level, seconds), 0);
        return site;
    }

    /** From {@code distance} blocks in front of the pad, as in the guided view: with the picture, whatever the distance. */
    private static List<ArfSound> looping(RocketView site, double distance) {
        site.hearing.listen(site, site.toWorld(0, 2, distance), true);
        return RocketCues.LOOPS.stream().filter(loop -> site.hearing.of(loop.from()) != null && loop.volume().at(site.timing, site.hearing.of(loop.from())) > 0)
                .map(Loop::sound).toList();
    }

    private static long count(RocketMotion.Timing timing, ArfSound sound) {
        return RocketCues.of(timing).stream().filter(cue -> cue.sound() == sound).count();
    }

    @Test
    void everyCueOfEveryFlight_fallsWithinIt() {
        for (Grade grade : Grade.values()) {
            for (RocketSite.Level level : RocketSite.LEVELS) {
                RocketMotion.Timing timing = grade.at(level.index());
                for (Cue cue : RocketCues.of(timing)) {
                    assertTrue(cue.at() > 0 && cue.at() < timing.end, grade + " level " + level.index() + ": " + cue);
                    assertTrue(cue.volume() > 0 && cue.volume() <= 1 && cue.pitch() >= 0.5F && cue.pitch() <= 2, cue.toString());
                }
            }
        }
    }

    @Test
    void theReturnOfTheBoosters_isHeardOnlyWhenTheyFlew() {
        RocketMotion.Timing with = Grade.GOAL.at(RocketSite.LAST_LEVEL), without = Grade.ORDINARY.at(RocketSite.LAST_LEVEL);

        assertTrue(with.boosters && !without.boosters, "setup");
        assertEquals(List.of(1L, 3L), List.of(count(with, ArfSound.SEPARATION), count(with, ArfSound.SONIC_KNOCK)));
        assertEquals(List.of(0L, 1L), List.of(count(without, ArfSound.SEPARATION), count(without, ArfSound.SONIC_KNOCK)));
        assertTrue(RocketCues.of(without).stream().noneMatch(cue -> cue.from() == From.RIGHT || cue.from() == From.LEFT));
    }

    @Test
    void nothingLoops_whileTheRocketWaits() {
        for (RocketShow.Size size : RocketShow.Size.values()) {
            double end = size.grade().at(RocketSite.LAST_LEVEL).end;
            for (double seconds : new double[]{-RocketMotion.LOADING - 1, -10, 0.1, end + 0.1, end + 500}) {
                assertEquals(List.of(), looping(at(size, RocketSite.LAST_LEVEL, seconds), NEAR), size + " at " + seconds + " s");
                assertEquals(List.of(), looping(at(size, RocketSite.LAST_LEVEL, seconds), 200), size + " far, at " + seconds + " s");
            }
        }
    }

    @Test
    void theEngines_areHeardOnlyWhileTheyBurn() {
        RocketMotion.Timing timing = Grade.STAGE.at(RocketSite.LAST_LEVEL);

        List<ArfSound> liftoff = looping(at(RocketShow.Size.STAGE, RocketSite.LAST_LEVEL, timing.liftoff + 1), NEAR);
        List<ArfSound> falling = looping(at(RocketShow.Size.STAGE, RocketSite.LAST_LEVEL, timing.shipCaught - 30), NEAR);

        assertEquals(List.of(ArfSound.ROAR_NEAR, ArfSound.ROAR_DEEP, ArfSound.ROAR_CRACKLE), liftoff);
        assertEquals(List.of(), falling);
    }

    @Test
    void theFarRoar_isOnlyForWhoeverIsFar() {
        RocketView site = at(RocketShow.Size.ORDINARY, 0, Grade.ORDINARY.at(0).liftoff + 1);

        assertFalse(looping(site, NEAR).contains(ArfSound.ROAR_FAR));
        assertTrue(looping(site, 120).contains(ArfSound.ROAR_FAR));
    }

    @Test
    void thePumps_runOnlyWhileTheTanksFill() {
        RocketMotion.Timing timing = Grade.ORDINARY.at(0);

        assertEquals(List.of(ArfSound.PUMP_LOOP), looping(at(RocketShow.Size.ORDINARY, 0, (timing.refuel() + timing.refuelled()) / 2), NEAR));
        assertEquals(List.of(), looping(at(RocketShow.Size.ORDINARY, 0, timing.refuelled() + 0.1), NEAR));
    }

    /** A flight's cues against what the pose shows: a new motion or model that shifts one from the other fails here. */
    @Test
    void everySound_fallsOnWhatIsSeen() {
        List<String> wrong = new ArrayList<>();
        for (RocketShow.Size size : RocketShow.Size.values()) {
            for (RocketSite.Level level : RocketSite.LEVELS) {
                RocketMotion.Timing timing = size.grade().at(level.index());
                Seen seen = new Seen(size, level.index(), wrong);
                seen.at(timing.ignition, ArfSound.IGNITION, pose -> pose.flames[RocketPose.SHIP] > 0);
                seen.at(timing.liftoff, ArfSound.METAL_CATCH, pose -> pose.get(RocketBone.SHIP, RocketPose.Y) > 0.05);
                seen.at(timing.shipCaught - RocketMotion.SHIP_WARM - 0.4, ArfSound.RELIGHT, pose -> pose.flames[RocketPose.SHIP] > 0);
                seen.at(timing.shipCaught, ArfSound.METAL_CATCH, pose -> pose.flames[RocketPose.SHIP] == 0);
                seen.at(timing.seated(), ArfSound.DELIVERY_CLUNK, pose -> pose.get(RocketBone.SHIP, RocketPose.Y) < 0.001);
                if (timing.boosters) {
                    seen.at(timing.separation, ArfSound.SEPARATION, pose -> pose.flames[RocketPose.RIGHT] == 0);
                    seen.at(timing.separation + RocketMotion.BOOST[0], ArfSound.RELIGHT, pose -> pose.flames[RocketPose.RIGHT] > 0);
                    seen.at(timing.boostersCaught - RocketMotion.WARM, ArfSound.RELIGHT, pose -> pose.flames[RocketPose.RIGHT] > 0);
                    seen.at(timing.boostersCaught, ArfSound.METAL_CATCH, pose -> pose.flames[RocketPose.RIGHT] == 0);
                    seen.at(timing.boostersCaught + 0.45, ArfSound.METAL_CATCH, pose -> pose.flames[RocketPose.LEFT] == 0);
                }
            }
        }

        assertEquals(List.of(), wrong);
    }

    private record Seen(RocketShow.Size size, int level, List<String> wrong) {
        /** How far a sound may be from its picture, in seconds: less than anyone notices. */
        private static final double CLOSE = 0.2;

        /** There is a {@code sound} at {@code moment}, and what it goes with is not there just before it and is just after. */
        void at(double moment, ArfSound sound, Predicate<RocketPose> shows) {
            boolean isHeard = RocketCues.of(size.grade().at(level)).stream().anyMatch(cue -> cue.sound() == sound && Math.abs(cue.at() - moment) < 0.01);
            if (!isHeard || shows.test(RocketCuesTest.at(size, level, moment - CLOSE).pose) || !shows.test(RocketCuesTest.at(size, level, moment + CLOSE).pose)) {
                wrong.add("%s level %d: %s at %.1f s, heard %s".formatted(size, level, sound, moment, isHeard));
            }
        }
    }
}
