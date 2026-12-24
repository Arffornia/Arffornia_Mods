package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.Cue;
import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.From;
import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.Loop;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Supplier;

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

    private static List<Supplier<SoundEvent>> looping(RocketView site, double distance) {
        return RocketCues.LOOPS.stream().filter(loop -> loop.volume().at(site, distance) > 0).<Supplier<SoundEvent>>map(Loop::sound).toList();
    }

    private static long count(RocketMotion.Timing timing, Supplier<SoundEvent> sound) {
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
        assertEquals(List.of(1L, 2L), List.of(count(with, ModSounds.SEPARATION), count(with, ModSounds.SONIC_KNOCK)));
        assertEquals(List.of(0L, 1L), List.of(count(without, ModSounds.SEPARATION), count(without, ModSounds.SONIC_KNOCK)));
        assertTrue(RocketCues.of(without).stream().noneMatch(cue -> cue.from() == From.BOOSTERS));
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

        List<Supplier<SoundEvent>> liftoff = looping(at(RocketShow.Size.STAGE, RocketSite.LAST_LEVEL, timing.liftoff + 1), NEAR);
        List<Supplier<SoundEvent>> falling = looping(at(RocketShow.Size.STAGE, RocketSite.LAST_LEVEL, timing.shipCaught - 30), NEAR);

        assertEquals(List.of(ModSounds.ROAR_NEAR, ModSounds.ROAR_DEEP, ModSounds.ROAR_CRACKLE), liftoff);
        assertEquals(List.of(), falling);
    }

    @Test
    void theFarRoar_isOnlyForWhoeverIsFar() {
        RocketView site = at(RocketShow.Size.ORDINARY, 0, Grade.ORDINARY.at(0).liftoff + 1);

        assertFalse(looping(site, NEAR).contains(ModSounds.ROAR_FAR));
        assertTrue(looping(site, 120).contains(ModSounds.ROAR_FAR));
    }

    @Test
    void thePumps_runOnlyWhileTheTanksFill() {
        RocketMotion.Timing timing = Grade.ORDINARY.at(0);

        assertEquals(List.of(ModSounds.PUMP_LOOP), looping(at(RocketShow.Size.ORDINARY, 0, (timing.refuel() + timing.refuelled()) / 2), NEAR));
        assertEquals(List.of(), looping(at(RocketShow.Size.ORDINARY, 0, timing.refuelled() + 0.1), NEAR));
    }
}
