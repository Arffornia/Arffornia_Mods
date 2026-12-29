package fr.thegostsniperfr.arffornia.tutorial;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A player's state in one tutorial (spec 023 State per player). The transitions follow the state diagram of the spec;
 * one that the diagram does not allow leaves the progress as it is.
 *
 * @param step     the current step, always a checkpoint: where a resume starts
 * @param version  the version of the file last played
 * @param rewarded the rewards were granted; kept by a replay, so they are granted once whatever the version
 * @param filmShown the opening film played by itself once; it never does again, whatever the version
 */
public record TutorialProgress(TutorialStatus status, String step, int version, long startedAt, long completedAt, int attempts,
                               boolean rewarded, boolean filmShown) {
    public static final TutorialProgress NOT_STARTED = new TutorialProgress(TutorialStatus.NOT_STARTED, "", 0, 0, 0, 0, false, false);

    public static final Codec<TutorialProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TutorialStatus.CODEC.fieldOf("status").forGetter(TutorialProgress::status),
            Codec.STRING.optionalFieldOf("step", "").forGetter(TutorialProgress::step),
            Codec.INT.optionalFieldOf("version", 0).forGetter(TutorialProgress::version),
            Codec.LONG.optionalFieldOf("started_at", 0L).forGetter(TutorialProgress::startedAt),
            Codec.LONG.optionalFieldOf("completed_at", 0L).forGetter(TutorialProgress::completedAt),
            Codec.INT.optionalFieldOf("attempts", 0).forGetter(TutorialProgress::attempts),
            Codec.BOOL.optionalFieldOf("rewarded", false).forGetter(TutorialProgress::rewarded),
            Codec.BOOL.optionalFieldOf("film_shown", false).forGetter(TutorialProgress::filmShown)
    ).apply(instance, TutorialProgress::new));

    /** Begin, resume or replay: a paused tutorial resumes at its step, any other one starts at {@code firstStep}. */
    public TutorialProgress begin(int fileVersion, String firstStep, long now) {
        return switch (status) {
            case IN_PROGRESS -> this;
            case PAUSED -> new TutorialProgress(TutorialStatus.IN_PROGRESS, step.isEmpty() ? firstStep : step, fileVersion, startedAt, completedAt, attempts, rewarded, filmShown);
            case NOT_STARTED, SKIPPED, COMPLETED ->
                    new TutorialProgress(TutorialStatus.IN_PROGRESS, firstStep, fileVersion, now, completedAt, attempts + 1, rewarded, filmShown);
        };
    }

    public boolean isResume() {
        return status == TutorialStatus.PAUSED;
    }

    public TutorialProgress paused() {
        return status == TutorialStatus.IN_PROGRESS ? with(TutorialStatus.PAUSED) : this;
    }

    public TutorialProgress completed(long now) {
        return status == TutorialStatus.IN_PROGRESS
                ? new TutorialProgress(TutorialStatus.COMPLETED, step, version, startedAt, now, attempts, rewarded, filmShown) : this;
    }

    public TutorialProgress skipped() {
        return status == TutorialStatus.IN_PROGRESS || status == TutorialStatus.PAUSED ? with(TutorialStatus.SKIPPED) : this;
    }

    /** A lesson the goal line proposes, refused by the player, who may never have opened it. */
    public TutorialProgress putOff() {
        return status == TutorialStatus.NOT_STARTED ? with(TutorialStatus.SKIPPED) : skipped();
    }

    public TutorialProgress atStep(String stepId) {
        return new TutorialProgress(status, stepId, version, startedAt, completedAt, attempts, rewarded, filmShown);
    }

    public TutorialProgress withRewarded() {
        return new TutorialProgress(status, step, version, startedAt, completedAt, attempts, true, filmShown);
    }

    public TutorialProgress withFilmShown() {
        return new TutorialProgress(status, step, version, startedAt, completedAt, attempts, rewarded, true);
    }

    /** {@code /tutorial admin reset}: back to not started; the reward flag stays unless {@code clearRewards}. */
    public TutorialProgress reset(boolean clearRewards) {
        return new TutorialProgress(TutorialStatus.NOT_STARTED, "", 0, 0, 0, 0, rewarded && !clearRewards, false);
    }

    private TutorialProgress with(TutorialStatus next) {
        return new TutorialProgress(next, step, version, startedAt, completedAt, attempts, rewarded, filmShown);
    }
}
