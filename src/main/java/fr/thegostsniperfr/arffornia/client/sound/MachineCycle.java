package fr.thegostsniperfr.arffornia.client.sound;

import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

/** When a machine makes which sound, from whether it works, one tick after the other. At rest nothing loops: it is heard once in a while. */
final class MachineCycle {
    enum Moment { START, STOP, REST }

    /** @param loopAfter ticks from the start of the work to its loop, so that the loop goes with the model's {@code working} clip */
    record Lengths(int loopAfter, int stop, int rest) {
    }

    private final Lengths lengths;
    private final IntSupplier quiet;
    private boolean isSeen;
    private boolean isWorking;
    private int sinceChange;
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
            sinceChange = lengths.loopAfter();
            untilRest = quiet.getAsInt();
            return null;
        }
        if (working != isWorking) {
            isWorking = working;
            sinceChange = 0;
            untilRest = lengths.stop() + quiet.getAsInt();
            return working ? Moment.START : Moment.STOP;
        }
        sinceChange++;
        if (!isWorking && --untilRest <= 0) {
            untilRest = lengths.rest() + quiet.getAsInt();
            return Moment.REST;
        }
        return null;
    }

    boolean isLooping() {
        return isWorking && sinceChange >= lengths.loopAfter();
    }
}
