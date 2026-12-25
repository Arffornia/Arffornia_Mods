package fr.thegostsniperfr.arffornia.client.sound;

import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

/** When a machine makes which sound, from whether it works, one tick after the other. At rest nothing loops: it is heard once in a while. */
final class MachineCycle {
    enum Moment { START, STOP, REST }

    /** @param loopAfter ticks from the start of the work to its loop, so that the loop goes with the model's {@code working} clip */
    record Lengths(int loopAfter, int stop, int rest) {
    }

    /** A machine fed one item at a time pauses this briefly between two: it goes on, it does not start and stop each time. */
    static final int SHORT_PAUSE = 100;
    /** The loop is full while the player sees the machine start, then sinks to a background they can work beside. */
    static final int SETTLES_FROM = 200, SETTLES_TO = 600;
    static final float SETTLED = 0.5F;

    private final Lengths lengths;
    private final IntSupplier quiet;
    private boolean isSeen;
    private boolean isWorking;
    private int sinceChange;
    private int sinceStop = Integer.MAX_VALUE;
    private int worked;
    private int untilRest;

    /** @param quiet how many ticks of silence to leave before the next sound of rest */
    MachineCycle(Lengths lengths, IntSupplier quiet) {
        this.lengths = lengths;
        this.quiet = quiet;
    }

    @Nullable
    Moment tick(boolean working) {
        if (!isSeen) {
            // A machine first met at work, as when its chunk loads, does not start again.
            isSeen = true;
            isWorking = working;
            sinceChange = Math.max(lengths.loopAfter(), SHORT_PAUSE);
            worked = working ? SETTLES_TO : 0;
            untilRest = quiet.getAsInt();
            return null;
        }
        if (sinceStop < Integer.MAX_VALUE) {
            sinceStop++;
        }
        if (working != isWorking) {
            isWorking = working;
            return working ? started() : stopped();
        }
        sinceChange++;
        if (isWorking) {
            worked++;
        } else if (--untilRest <= 0) {
            untilRest = lengths.rest() + quiet.getAsInt();
            return Moment.REST;
        }
        return null;
    }

    @Nullable
    private Moment started() {
        boolean goesOn = sinceChange < SHORT_PAUSE;
        sinceChange = goesOn ? lengths.loopAfter() : 0;
        worked = goesOn ? worked : 0;
        return goesOn ? null : Moment.START;
    }

    @Nullable
    private Moment stopped() {
        boolean isOneOfMany = sinceStop < 2 * SHORT_PAUSE;
        sinceChange = 0;
        sinceStop = 0;
        untilRest = lengths.stop() + quiet.getAsInt();
        return isOneOfMany ? null : Moment.STOP;
    }

    boolean isLooping() {
        return isWorking && sinceChange >= lengths.loopAfter();
    }

    float loudness() {
        return Mth.clampedMap(worked, SETTLES_FROM, SETTLES_TO, 1, SETTLED);
    }
}
