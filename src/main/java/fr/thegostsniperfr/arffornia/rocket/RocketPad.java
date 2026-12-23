package fr.thegostsniperfr.arffornia.rocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * What the server remembers of one team's rocket: how big its site is, its last flight, since when the crane loads and
 * the biggest flight asked for while one is in the air. Changes only when something happens, never per tick; where
 * everything stands between two changes follows from the world clock.
 */
public final class RocketPad {
    public static final int LOADING_TICKS = (int) (RocketMotion.LOADING * 20);
    private static final long NOT_LOADING = Long.MIN_VALUE;

    /** A moment to draw: {@code seconds} after the lever on {@code timing}'s clock; before the crane starts it is far below zero. */
    public record Moment(RocketMotion.Timing timing, double seconds) {
        public boolean flying() {
            return seconds >= 0 && seconds < timing.end;
        }
    }

    private record Saved(int level, Optional<RocketShow> show, long loadingSince, Optional<RocketShow.Size> waiting) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, RocketSite.LAST_LEVEL).fieldOf("level").forGetter(Saved::level),
                RocketShow.CODEC.optionalFieldOf("show").forGetter(Saved::show),
                Codec.LONG.optionalFieldOf("loading_since", NOT_LOADING).forGetter(Saved::loadingSince),
                RocketShow.Size.CODEC.optionalFieldOf("waiting").forGetter(Saved::waiting)
        ).apply(instance, Saved::new));
    }

    public static final Codec<RocketPad> CODEC = Saved.CODEC.xmap(RocketPad::new, pad ->
            new Saved(pad.level, Optional.ofNullable(pad.show), pad.loadingSince, Optional.ofNullable(pad.waiting)));

    private int level;
    @Nullable
    private RocketShow show;
    private long loadingSince = NOT_LOADING;
    @Nullable
    private RocketShow.Size waiting;

    public RocketPad() {
    }

    private RocketPad(Saved saved) {
        level = saved.level();
        show = saved.show().orElse(null);
        loadingSince = saved.loadingSince();
        waiting = saved.waiting().orElse(null);
    }

    public int level() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    @Nullable
    public RocketShow show() {
        return show;
    }

    /** Replaces the flight as it is; for commands and pictures. */
    public void setShow(@Nullable RocketShow show) {
        this.show = show;
        loadingSince = NOT_LOADING;
        waiting = null;
    }

    @Nullable
    public RocketShow.Size waiting() {
        return waiting;
    }

    /** From the lever, or from the crane when it was pulled early, until the rocket is fuelled again. */
    public boolean isBusy(long tick) {
        return show != null && !show.isOver(tick);
    }

    public boolean isLoading() {
        return loadingSince != NOT_LOADING;
    }

    /** The crane works on a complete goal, once the rocket is there. Returns whether something changed. */
    public boolean goal(boolean isComplete, long tick) {
        boolean loads = isComplete && !isBusy(tick);
        if (loads == isLoading()) {
            return false;
        }
        loadingSince = loads ? tick : NOT_LOADING;
        return true;
    }

    /** The lever: the flight leaves now, once the crane is done, or after the one in the air; what is
     * handed in before the engines light goes up with it. Returns the ticks to wait, or -1 when it is behind another. */
    public long launch(RocketShow.Size size, long tick) {
        if (show != null && !show.holding() && show.leverTick() >= tick) {
            show = RocketShow.at(size.compareTo(show.size()) > 0 ? size : show.size(), show.level(), show.leverTick());
            return show.leverTick() - tick;
        }
        if (isBusy(tick)) {
            waiting = waiting == null || size.compareTo(waiting) > 0 ? size : waiting;
            return -1;
        }
        long lever = isLoading() ? Math.max(tick, loadingSince + LOADING_TICKS) : tick;
        show = RocketShow.at(size, level, lever);
        loadingSince = NOT_LOADING;
        return lever - tick;
    }

    /** A stage opened: the flight that opened it becomes the big one while its engines are cold, otherwise the next does. */
    public void stageOpened(long tick) {
        if (show != null && isBusy(tick) && !show.holding() && show.seconds(tick) < 1) {
            show = RocketShow.at(RocketShow.Size.STAGE, show.level(), show.leverTick());
        } else if (show == null || show.size() != RocketShow.Size.STAGE || !isBusy(tick)) {
            launch(RocketShow.Size.STAGE, tick);
        }
    }

    /** The rocket is back: what waited is loaded and leaves on its own. Returns whether something changed. */
    public boolean settle(long tick) {
        if (waiting == null || isBusy(tick)) {
            return false;
        }
        show = RocketShow.at(waiting, level, tick + LOADING_TICKS);
        loadingSince = NOT_LOADING;
        waiting = null;
        return true;
    }

    public Moment moment(double tick) {
        if (show != null && !show.isOver(tick)) {
            return new Moment(show.timing(), show.seconds(tick));
        }
        RocketMotion.Timing rest = RocketMotion.Grade.ORDINARY.at(level);
        double since = isLoading() ? (tick - loadingSince) / 20 - RocketMotion.LOADING : -RocketMotion.LOADING - 1;
        return new Moment(rest, Math.min(-1e-4, since));
    }
}
