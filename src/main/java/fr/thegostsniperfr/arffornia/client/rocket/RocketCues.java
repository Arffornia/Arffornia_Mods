package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * What a flight sounds like: the sounds of one moment, and the loops, whose volume is read from the pose so that they are
 * silent whenever nothing moves or burns. From {@code sounds/rocket_timeline.json} of Arffornia_Assets, on this mod's own timing.
 */
final class RocketCues {
    /** Where a sound comes from. */
    enum From { PAD, TOWER, SHIP, BOOSTERS }

    record Cue(double at, Supplier<SoundEvent> sound, float volume, float pitch, From from) {
    }

    interface Level {
        /** @param distance from the listener to where the sound comes from, in blocks */
        float at(RocketView site, double distance);
    }

    record Loop(Supplier<SoundEvent> sound, From from, Level volume, Level pitch) {
    }

    /** The arms' last knock falls this long after the start of its sound, on the moment they close. */
    private static final double ARMS_CLOSE = 1.8;
    /** The left booster is caught this long after the right one. */
    private static final double SECOND_CATCH = 0.45;
    /** Between these distances the far roar takes over from the near one, which it would double at the foot of the tower. */
    private static final double FAR_FROM = 40, FAR_TO = 110;

    static final List<Loop> LOOPS = List.of(
            engine(ModSounds.ROAR_NEAR, From.SHIP, Grade.ORDINARY), engine(ModSounds.ROAR_NEAR, From.BOOSTERS, Grade.ORDINARY),
            engine(ModSounds.ROAR_DEEP, From.SHIP, Grade.GOAL), engine(ModSounds.ROAR_DEEP, From.BOOSTERS, Grade.GOAL),
            engine(ModSounds.ROAR_CRACKLE, From.SHIP, Grade.STAGE), engine(ModSounds.ROAR_CRACKLE, From.BOOSTERS, Grade.STAGE),
            farEngine(From.SHIP), farEngine(From.BOOSTERS),
            new Loop(ModSounds.ARMS_MOVE, From.TOWER, (site, distance) -> armsClosing(site) ? 0.8F : winching(site) ? 0.9F : 0,
                    (site, distance) -> winching(site) ? 0.84F : 1),
            new Loop(ModSounds.PUMP_LOOP, From.PAD, (site, distance) -> fuelling(site) ? 0.9F : 0,
                    (site, distance) -> 0.9F + 0.2F * (float) Mth.clamp(Mth.inverseLerp(site.seconds, site.timing.refuel(), site.timing.refuelled()), 0, 1)));

    private RocketCues() {
    }

    private static Loop engine(Supplier<SoundEvent> sound, From from, Grade smallest) {
        return new Loop(sound, from, (site, distance) -> site.timing.grade.compareTo(smallest) < 0 ? 0 : power(site, from), (site, distance) -> 1);
    }

    private static Loop farEngine(From from) {
        return new Loop(ModSounds.ROAR_FAR, from, (site, distance) -> power(site, from) * (float) Mth.smoothstep(Mth.clamp(Mth.inverseLerp(distance, FAR_FROM, FAR_TO), 0, 1)),
                (site, distance) -> 1);
    }

    /** How hard the engines burn. Until the boosters leave, the ship's roar stands for all of them. */
    private static float power(RocketView site, From from) {
        if (!site.flying()) {
            return 0;
        }
        float[] flames = site.pose.flames;
        float flame = from == From.SHIP ? flames[RocketPose.SHIP]
                : site.seconds < site.timing.separation ? 0 : Math.max(flames[RocketPose.RIGHT], flames[RocketPose.LEFT]);
        return flame * strength(site.timing.grade);
    }

    private static float strength(Grade grade) {
        return switch (grade) {
            case ORDINARY -> 0.7F;
            case GOAL -> 0.9F;
            case STAGE -> 1;
        };
    }

    private static boolean armsClosing(RocketView site) {
        return site.timing.boosters && site.seconds >= site.timing.hugFrom && site.seconds < site.timing.hugTo - ARMS_CLOSE;
    }

    private static boolean winching(RocketView site) {
        return site.seconds >= site.timing.lowering() && site.seconds < site.timing.seated();
    }

    private static boolean fuelling(RocketView site) {
        return site.seconds >= site.timing.refuel() && site.seconds < site.timing.refuelled();
    }

    static List<Cue> of(RocketMotion.Timing g) {
        boolean ordinary = g.grade == Grade.ORDINARY;
        List<Cue> cues = new ArrayList<>();
        for (int left = (int) g.liftoff; left > g.liftoff - g.ignition; left--) {
            cues.add(new Cue(g.liftoff - left, ModSounds.COUNTDOWN_TICK, 1, left <= 3 ? 1.12F : 1, From.PAD));
        }
        cues.add(new Cue(0.25, ModSounds.HORN, ordinary ? 0.5F : 0.9F, 1, From.TOWER));
        if (g.grade == Grade.STAGE) {
            cues.add(new Cue(3.1, ModSounds.HORN, 0.8F, 1.335F, From.TOWER));
        }
        cues.add(new Cue(g.ignition - (ordinary ? 1.2 : 2.6), ModSounds.VENT, 0.8F, 1, From.PAD));
        if (!ordinary) {
            cues.add(new Cue(g.ignition - 2.2, ModSounds.VENT, 0.6F, 0.7F, From.PAD));
        }
        cues.add(new Cue(g.ignition, ModSounds.IGNITION, ordinary ? 0.7F : 1, 1, From.SHIP));
        cues.add(new Cue(g.liftoff, ModSounds.METAL_CATCH, 0.45F, 1.25F, From.PAD));
        if (g.boosters) {
            cues.add(new Cue(g.liftoff - 3.6, ModSounds.ARMS_CLOSE, 0.8F, 1.06F, From.TOWER));
            cues.add(new Cue(g.separation, ModSounds.SEPARATION, 1, 1, From.BOOSTERS));
            cues.add(new Cue(g.separation + RocketMotion.BOOST[0], ModSounds.RELIGHT, 0.5F, 1.1F, From.BOOSTERS));
            cues.add(new Cue(g.boostersCaught - RocketMotion.WARM - 0.6, ModSounds.SONIC_KNOCK, 1, 1, From.BOOSTERS));
            cues.add(new Cue(g.boostersCaught - RocketMotion.WARM, ModSounds.RELIGHT, 0.9F, 1, From.BOOSTERS));
            cues.add(new Cue(g.boostersCaught, ModSounds.METAL_CATCH, 0.9F, 1.1F, From.TOWER));
            cues.add(new Cue(g.boostersCaught + SECOND_CATCH, ModSounds.METAL_CATCH, 0.9F, 1.02F, From.TOWER));
            cues.add(new Cue(g.boostersCaught + 2.5, ModSounds.COOLDOWN_TICKS, 0.8F, 1.05F, From.TOWER));
            cues.add(new Cue(g.hugTo - ARMS_CLOSE, ModSounds.ARMS_CLOSE, 0.9F, 1, From.TOWER));
        }
        double burn = g.shipCaught - RocketMotion.SHIP_WARM - 0.4;
        cues.add(new Cue(burn - 0.6, ModSounds.SONIC_KNOCK, ordinary ? 0.6F : 1, 0.94F, From.SHIP));
        cues.add(new Cue(burn, ModSounds.RELIGHT, ordinary ? 0.7F : 1, 0.92F, From.SHIP));
        cues.add(new Cue(g.shipCaught, ModSounds.METAL_CATCH, ordinary ? 0.8F : 1, 0.9F, From.TOWER));
        cues.add(new Cue(g.shipCaught + 1.6, ModSounds.COOLDOWN_TICKS, 0.8F, 0.95F, From.TOWER));
        cues.add(new Cue(g.seated(), ModSounds.DELIVERY_CLUNK, 1, 0.7F, From.PAD));
        cues.add(new Cue(g.refuel() - 0.27, ModSounds.DELIVERY_CLUNK, 0.6F, 1.2F, From.PAD));
        cues.add(new Cue(g.refuelled(), ModSounds.VENT, 0.9F, 1, From.PAD));
        cues.add(new Cue(g.end - 0.4, ModSounds.HORN, 0.35F, 1.5F, From.TOWER));
        return cues;
    }
}
