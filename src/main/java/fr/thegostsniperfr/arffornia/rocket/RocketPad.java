package fr.thegostsniperfr.arffornia.rocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the server remembers of one team's rocket: how big its site is, its last flight, since when the crane loads and
 * the last stage its big flight was flown for. Changes only when something happens, never per tick; where
 * everything stands between two changes follows from the world clock.
 */
public final class RocketPad {
    public static final int LOADING_TICKS = (int) (RocketMotion.LOADING * 20);
    private static final long NOT_LOADING = Long.MIN_VALUE;
    /** The stage flown for is not known: a new site, or one saved before stages had their flight. */
    private static final int NOT_KNOWN = 0;

    /** What a stage that opened does to the rocket. */
    public enum Opening {
        /** Its flight is known already, or the site is new. */
        NONE,
        /** The goal's flight that opened it is the big one. */
        CARRIED,
        /** The crane takes the module aboard, then the rocket leaves. */
        LEAVES,
        /** Another flight is out: this one leaves when that rocket is back. */
        WAITS
    }

    /** A moment to draw: {@code seconds} after the lever on {@code timing}'s clock; before the crane starts it is far below zero. */
    public record Moment(RocketMotion.Timing timing, double seconds) {
        public boolean flying() {
            return seconds >= 0 && seconds < timing.end;
        }
    }

    /** A part of the module that closes {@code stage}. */
    private record Brought(int stage, String item) {
        static final Codec<Brought> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("stage").forGetter(Brought::stage),
                Codec.STRING.fieldOf("item").forGetter(Brought::item)
        ).apply(instance, Brought::new));
    }

    private record Saved(int level, Optional<RocketShow> show, long loadingSince, int flownStage, boolean isForAStage, List<Brought> module, List<String> aboard) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, RocketSite.LAST_LEVEL).fieldOf("level").forGetter(Saved::level),
                RocketShow.CODEC.optionalFieldOf("show").forGetter(Saved::show),
                Codec.LONG.optionalFieldOf("loading_since", NOT_LOADING).forGetter(Saved::loadingSince),
                Codec.INT.optionalFieldOf("flown_stage", NOT_KNOWN).forGetter(Saved::flownStage),
                Codec.BOOL.optionalFieldOf("for_a_stage", false).forGetter(Saved::isForAStage),
                Brought.CODEC.listOf().optionalFieldOf("module", List.of()).forGetter(Saved::module),
                Codec.STRING.listOf().optionalFieldOf("aboard", List.of()).forGetter(Saved::aboard)
        ).apply(instance, Saved::new));
    }

    public static final Codec<RocketPad> CODEC = Saved.CODEC.xmap(RocketPad::new, pad ->
            new Saved(pad.level, Optional.ofNullable(pad.show), pad.loadingSince, pad.flownStage, pad.isForAStage, List.copyOf(pad.module), pad.aboard));

    private int level;
    @Nullable
    private RocketShow show;
    private long loadingSince = NOT_LOADING;
    private int flownStage = NOT_KNOWN;
    /** The flight under way counts for {@link #flownStage}; false for a goal's flight, even one expected to open a stage. */
    private boolean isForAStage;
    /** The parts of modules brought here that no flight took yet; the next stage's can come while a flight is still owed. */
    private final List<Brought> module = new ArrayList<>();
    /** Item ids of the module the crane takes aboard for the flight under way. */
    private List<String> aboard = List.of();

    public RocketPad() {
    }

    private RocketPad(Saved saved) {
        level = saved.level();
        show = saved.show().orElse(null);
        loadingSince = saved.loadingSince();
        flownStage = saved.flownStage();
        isForAStage = saved.isForAStage();
        module.addAll(saved.module());
        aboard = saved.aboard();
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
        isForAStage = false;
        loadingSince = NOT_LOADING;
        aboard = List.of();
    }

    /** The team is at {@code stage} without anything to celebrate: a site just finished, first read, or a team that started over. */
    public void stageWas(int stage) {
        if (flownStage == NOT_KNOWN || flownStage > stage) {
            flownStage = stage;
        }
    }

    /** Part of the module of {@code stage} was delivered here. */
    public void bringModule(int stage, String item) {
        Brought part = new Brought(stage, item);
        if (!module.contains(part)) {
            module.add(part);
        }
    }

    /** What the crane takes aboard before the flight under way: the module that opened a stage, or nothing for a goal's flight. */
    public List<String> aboard() {
        return aboard;
    }

    /** From the lever, or from the crane when it was pulled early, until the rocket is fuelled again. */
    public boolean isBusy(long tick) {
        return show != null && !show.isOver(tick);
    }

    /** Whether the rocket stands on its pad: until it lifts off, and again once the tower has set it down. */
    public boolean isRocketThere(long tick) {
        return !isBusy(tick) || show.seconds(tick) < show.timing().liftoff || show.seconds(tick) >= show.timing().seated();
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

    /** Ticks until the crane is done with the goal on the quay, 0 when it is or has nothing to do. */
    public long loadingLeft(long tick) {
        return isLoading() ? Math.max(0, loadingSince + LOADING_TICKS - tick) : 0;
    }

    /** Ticks until the rocket is back and fuelled, 0 while it stands there. */
    public long awayFor(long tick) {
        return !isBusy(tick) ? 0 : show.holding() ? 1 : show.endTick() - tick;
    }

    /** The flight leaves now, or once the crane is done. Returns the ticks to wait, or -1 while the rocket is out: one flight at a time. */
    public long launch(RocketShow.Size size, long tick) {
        if (isBusy(tick)) {
            return -1;
        }
        long lever = tick + loadingLeft(tick);
        show = RocketShow.at(size, level, lever);
        isForAStage = false;
        loadingSince = NOT_LOADING;
        aboard = List.of();
        return lever - tick;
    }

    /** Whether a stage opened that no flight was flown for yet. */
    public boolean owesFlight(int openStage) {
        return flownStage != NOT_KNOWN && openStage > flownStage;
    }

    /**
     * Flies for {@code openStage} if that is still owed. Asked when the stage opens, when a flight ends and when the site
     * loads, so neither another flight nor a restart loses it.
     */
    public Opening openStage(int openStage, long tick) {
        if (!owesFlight(openStage)) {
            return Opening.NONE;
        }
        Opening opening;
        if (!isBusy(tick)) {
            show = RocketShow.at(RocketShow.Size.STAGE, level, tick + boardingTicks());
            loadingSince = NOT_LOADING;
            aboard = module.stream().filter(part -> part.stage() < openStage).map(Brought::item).distinct().toList();
            opening = Opening.LEAVES;
        } else if (!show.holding() && (show.seconds(tick) < 1 || show.size() == RocketShow.Size.STAGE && !isForAStage)) {
            // The website may answer long after the lift-off: the goal's flight that opened the stage was the big one already.
            show = RocketShow.at(RocketShow.Size.STAGE, show.level(), show.leverTick());
            opening = Opening.CARRIED;
        } else {
            return Opening.WAITS;
        }
        flownStage = openStage;
        isForAStage = true;
        module.removeIf(part -> part.stage() < openStage);
        return opening;
    }

    /** The crane's last trip: from there its work reads whole, without the wait of a full load. */
    private int boardingTicks() {
        return LOADING_TICKS / RocketSite.level(level).stands().size();
    }

    /** Whether the news of {@code openStage} waits for a lift-off that is on its way. */
    public boolean holdsNews(int openStage, long tick) {
        return isBusy(tick) && !show.holding() && (owesFlight(openStage) || isStageStillDown(tick));
    }

    private boolean isStageStillDown(long tick) {
        return show.size() == RocketShow.Size.STAGE && show.seconds(tick) < show.timing().liftoff;
    }

    /** Ticks until the big flight lifts off, the one under way or the one after it. */
    public long untilStageLiftoff(int openStage, long tick) {
        double liftoff = RocketShow.Size.STAGE.grade().at(level).liftoff;
        return owesFlight(openStage) ? awayFor(tick) + boardingTicks() + Math.round(liftoff * 20) : isBusy(tick) ? Math.round((liftoff - show.seconds(tick)) * 20) : 0;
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
