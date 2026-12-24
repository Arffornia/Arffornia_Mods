package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.sound.ArfSound;

import java.util.ArrayList;
import java.util.List;

/**
 * What a flight sounds like: the sounds of one moment, and the loops, whose volume is read from the pose so that they are
 * silent whenever nothing moves or burns. From {@code sounds/rocket_timeline.json} of Arffornia_Assets, on this mod's own timing.
 */
final class RocketCues {
    /** Where a sound comes from. */
    enum From { PAD, TOWER, SHIP, RIGHT, LEFT }

    record Cue(double at, ArfSound sound, float volume, float pitch, From from) {
    }

    interface Level {
        float at(RocketMotion.Timing timing, RocketHearing.Heard heard);
    }

    record Loop(ArfSound sound, From from, Level volume, Level pitch) {
    }

    /** The arms' last knock falls this long after the start of its sound, on the moment they close. */
    private static final double ARMS_CLOSE = 1.8;
    /** The left booster's own sounds are a little lower, so that the ear counts two. */
    private static final float LEFT_PITCH = 0.93F;
    /** Each booster roars alone once they have left the ship. */
    private static final float ONE_BOOSTER = 0.75F;
    /** A long sound of work is full for this long, then sinks to a background. */
    private static final double SETTLES_FROM = 6, SETTLES_TO = 14, SETTLED = 0.4;
    /** Between these distances the far roar takes over from the near one, which it would double at the foot of the tower. */
    private static final double FAR_FROM = 40, FAR_TO = 110;

    static final List<Loop> LOOPS = loops();

    private RocketCues() {
    }

    private static List<Loop> loops() {
        List<Loop> loops = new ArrayList<>();
        for (From from : List.of(From.SHIP, From.RIGHT, From.LEFT)) {
            loops.add(new Loop(ArfSound.ROAR_NEAR, from, (timing, heard) -> power(timing, heard, from) * (float) Math.sqrt(1 - farness(heard)), RocketCues::flat));
            loops.add(new Loop(ArfSound.ROAR_FAR, from, (timing, heard) -> power(timing, heard, from) * (float) Math.sqrt(farness(heard)), RocketCues::flat));
            loops.add(layer(ArfSound.ROAR_DEEP, from, Grade.GOAL));
            loops.add(layer(ArfSound.ROAR_CRACKLE, from, Grade.STAGE));
        }
        loops.add(new Loop(ArfSound.ARMS_MOVE, From.TOWER,
                (timing, heard) -> armsClosing(timing, heard.seconds()) ? 0.8F : winching(timing, heard.seconds()) ? 0.9F * settled(heard.seconds() - timing.lowering()) : 0,
                (timing, heard) -> winching(timing, heard.seconds()) ? 0.84F : 1));
        loops.add(new Loop(ArfSound.PUMP_LOOP, From.PAD, (timing, heard) -> fuelling(timing, heard.seconds()) ? 0.9F * settled(heard.seconds() - timing.refuel()) : 0,
                (timing, heard) -> 0.9F + 0.2F * (float) RocketMotion.linear(heard.seconds(), timing.refuel(), timing.refuelled())));
        return List.copyOf(loops);
    }

    private static Loop layer(ArfSound sound, From from, Grade smallest) {
        return new Loop(sound, from, (timing, heard) -> timing.grade.compareTo(smallest) < 0 ? 0 : power(timing, heard, from), RocketCues::flat);
    }

    private static float flat(RocketMotion.Timing timing, RocketHearing.Heard heard) {
        return 1;
    }

    private static double farness(RocketHearing.Heard heard) {
        return RocketMotion.ramp(heard.distance(), FAR_FROM, FAR_TO);
    }

    private static float settled(double since) {
        return (float) RocketMotion.mix(1, SETTLED, RocketMotion.ramp(since, SETTLES_FROM, SETTLES_TO));
    }

    /** How hard the engines burn. Until the boosters leave, the ship's roar stands for all of them. */
    private static float power(RocketMotion.Timing timing, RocketHearing.Heard heard, From from) {
        float[] flames = heard.pose().flames;
        float flame = from == From.SHIP ? flames[RocketPose.SHIP]
                : heard.seconds() < timing.separation ? 0 : ONE_BOOSTER * flames[from == From.RIGHT ? RocketPose.RIGHT : RocketPose.LEFT];
        return flame * strength(timing.grade);
    }

    private static float strength(Grade grade) {
        return switch (grade) {
            case ORDINARY -> 0.7F;
            case GOAL -> 0.9F;
            case STAGE -> 1;
        };
    }

    private static boolean armsClosing(RocketMotion.Timing timing, double seconds) {
        return timing.boosters && seconds >= timing.hugFrom && seconds < timing.hugTo - ARMS_CLOSE;
    }

    private static boolean winching(RocketMotion.Timing timing, double seconds) {
        return seconds >= timing.lowering() && seconds < timing.seated();
    }

    private static boolean fuelling(RocketMotion.Timing timing, double seconds) {
        return seconds >= timing.refuel() && seconds < timing.refuelled();
    }

    static List<Cue> of(RocketMotion.Timing g) {
        boolean ordinary = g.grade == Grade.ORDINARY;
        List<Cue> cues = new ArrayList<>();
        for (int left = (int) g.liftoff; left > g.liftoff - g.ignition; left--) {
            cues.add(new Cue(g.liftoff - left, ArfSound.COUNTDOWN_TICK, 1, left <= 3 ? 1.12F : 1, From.PAD));
        }
        cues.add(new Cue(0.25, ArfSound.HORN, ordinary ? 0.5F : 0.9F, 1, From.TOWER));
        if (g.grade == Grade.STAGE) {
            cues.add(new Cue(3.1, ArfSound.HORN, 0.8F, 1.335F, From.TOWER));
        }
        cues.add(new Cue(g.ignition - (ordinary ? 1.2 : 2.6), ArfSound.VENT, 0.8F, 1, From.PAD));
        if (!ordinary) {
            cues.add(new Cue(g.ignition - 2.2, ArfSound.VENT, 0.6F, 0.7F, From.PAD));
        }
        cues.add(new Cue(g.ignition, ArfSound.IGNITION, ordinary ? 0.7F : 1, 1, From.SHIP));
        cues.add(new Cue(g.liftoff, ArfSound.METAL_CATCH, 0.45F, 1.25F, From.PAD));
        if (g.boosters) {
            cues.add(new Cue(g.liftoff - 3.6, ArfSound.ARMS_CLOSE, 0.8F, 1.06F, From.TOWER));
            cues.add(new Cue(g.separation, ArfSound.SEPARATION, 1, 1, From.RIGHT));
            cues.add(new Cue(g.separation + RocketMotion.BOOST[0], ArfSound.RELIGHT, 0.5F, 1.1F, From.RIGHT));
            for (From side : List.of(From.RIGHT, From.LEFT)) {
                double caught = RocketMotion.caught(g, side == From.RIGHT ? 1 : -1);
                float pitch = side == From.RIGHT ? 1 : LEFT_PITCH;
                cues.add(new Cue(caught - RocketMotion.WARM - 0.6, ArfSound.SONIC_KNOCK, 1, pitch, side));
                cues.add(new Cue(caught - RocketMotion.WARM, ArfSound.RELIGHT, 0.9F, pitch, side));
                cues.add(new Cue(caught, ArfSound.METAL_CATCH, 0.9F, 1.1F * pitch, From.TOWER));
            }
            cues.add(new Cue(g.boostersCaught + 2.5, ArfSound.COOLDOWN_TICKS, 0.8F, 1.05F, From.TOWER));
            cues.add(new Cue(g.hugTo - ARMS_CLOSE, ArfSound.ARMS_CLOSE, 0.9F, 1, From.TOWER));
        }
        double burn = g.shipCaught - RocketMotion.SHIP_WARM - 0.4;
        cues.add(new Cue(burn - 0.6, ArfSound.SONIC_KNOCK, ordinary ? 0.6F : 1, 0.94F, From.SHIP));
        cues.add(new Cue(burn, ArfSound.RELIGHT, ordinary ? 0.7F : 1, 0.92F, From.SHIP));
        cues.add(new Cue(g.shipCaught, ArfSound.METAL_CATCH, ordinary ? 0.8F : 1, 0.9F, From.TOWER));
        cues.add(new Cue(g.shipCaught + 1.6, ArfSound.COOLDOWN_TICKS, 0.8F, 0.95F, From.TOWER));
        cues.add(new Cue(g.seated(), ArfSound.DELIVERY_CLUNK, 1, 0.7F, From.PAD));
        cues.add(new Cue(g.refuel() - 0.27, ArfSound.DELIVERY_CLUNK, 0.6F, 1.2F, From.PAD));
        cues.add(new Cue(g.refuelled(), ArfSound.VENT, 0.9F, 1, From.PAD));
        cues.add(new Cue(g.end - 0.4, ArfSound.HORN, 0.35F, 1.5F, From.TOWER));
        return cues;
    }
}
