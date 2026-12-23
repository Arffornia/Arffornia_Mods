package fr.thegostsniperfr.arffornia.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Server-side copy of one website progression: what machines placed for it may use.
 * A retired progression belongs to a soft-deleted team; its machines stop.
 * <p>
 * {@code completedMilestones} are row ids from the old routes (the current datapack gates by them);
 * {@code completedKeys} and {@code openStage} come from the keyed state of spec 017. {@code openStage} is
 * {@link #UNKNOWN_STAGE} until that state was read once. {@code targetKey} and {@code currentMilestoneId} name the same
 * target; the website keeps it after the milestone is done, so ask {@link #hasOpenTarget()} before showing it.
 */
public record ProgressionSnapshot(long id, Set<Integer> completedMilestones, @Nullable Integer currentMilestoneId,
                                  boolean retired, Set<String> completedKeys, int openStage, @Nullable String targetKey,
                                  @Nullable StageModule module) {
    public static final int UNKNOWN_STAGE = 0;

    public static final Codec<ProgressionSnapshot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("id").forGetter(ProgressionSnapshot::id),
            Codec.INT.listOf().fieldOf("completed").forGetter(s -> List.copyOf(s.completedMilestones())),
            Codec.INT.optionalFieldOf("target").forGetter(s -> Optional.ofNullable(s.currentMilestoneId())),
            Codec.BOOL.fieldOf("retired").forGetter(ProgressionSnapshot::retired),
            Codec.STRING.listOf().optionalFieldOf("completed_keys", List.of()).forGetter(s -> List.copyOf(s.completedKeys())),
            Codec.INT.optionalFieldOf("open_stage", UNKNOWN_STAGE).forGetter(ProgressionSnapshot::openStage),
            Codec.STRING.optionalFieldOf("target_key").forGetter(s -> Optional.ofNullable(s.targetKey())),
            StageModule.CODEC.optionalFieldOf("module").forGetter(s -> Optional.ofNullable(s.module()))
    ).apply(instance, (id, completed, target, retired, keys, openStage, targetKey, module) ->
            new ProgressionSnapshot(id, Set.copyOf(completed), target.orElse(null), retired, Set.copyOf(keys), openStage, targetKey.orElse(null), module.orElse(null))));

    public ProgressionSnapshot {
        completedMilestones = Set.copyOf(completedMilestones);
        completedKeys = Set.copyOf(completedKeys);
        module = module != null && module.stage() == openStage ? module : null;
    }

    /** A progression whose Noyau module is not known. */
    public ProgressionSnapshot(long id, Set<Integer> completedMilestones, @Nullable Integer currentMilestoneId, boolean retired,
                               Set<String> completedKeys, int openStage, @Nullable String targetKey) {
        this(id, completedMilestones, currentMilestoneId, retired, completedKeys, openStage, targetKey, null);
    }

    /** A progression whose target key is not known. */
    public ProgressionSnapshot(long id, Set<Integer> completedMilestones, @Nullable Integer currentMilestoneId, boolean retired,
                               Set<String> completedKeys, int openStage) {
        this(id, completedMilestones, currentMilestoneId, retired, completedKeys, openStage, null);
    }

    /** A progression known only through the old routes. */
    public ProgressionSnapshot(long id, Set<Integer> completedMilestones, @Nullable Integer currentMilestoneId, boolean retired) {
        this(id, completedMilestones, currentMilestoneId, retired, Set.of(), UNKNOWN_STAGE);
    }

    public boolean isCompleted(int milestoneId) {
        return completedMilestones.contains(milestoneId);
    }

    public boolean isCompleted(String milestoneKey) {
        return completedKeys.contains(milestoneKey);
    }

    public boolean isKeyedStateKnown() {
        return openStage != UNKNOWN_STAGE;
    }

    /** Stages are numbered from 1 and the first one is always open, also before the keyed state is known. */
    public boolean isStageOpen(int stage) {
        return stage <= Math.max(1, openStage);
    }

    public ProgressionSnapshot withCompletedMilestone(int milestoneId) {
        Set<Integer> completed = new HashSet<>(completedMilestones);
        completed.add(milestoneId);
        return new ProgressionSnapshot(id, completed, currentMilestoneId, retired, completedKeys, openStage, targetKey, module);
    }

    public ProgressionSnapshot withCompletedKey(String milestoneKey) {
        Set<String> keys = new HashSet<>(completedKeys);
        keys.add(milestoneKey);
        return new ProgressionSnapshot(id, completedMilestones, currentMilestoneId, retired, keys, openStage, targetKey, module);
    }

    public ProgressionSnapshot withoutCompletedKey(String milestoneKey) {
        Set<String> keys = new HashSet<>(completedKeys);
        keys.remove(milestoneKey);
        return new ProgressionSnapshot(id, completedMilestones, currentMilestoneId, retired, keys, openStage, targetKey, module);
    }

    public ProgressionSnapshot withKeyedState(Set<String> keys, int stage, boolean isRetired) {
        return new ProgressionSnapshot(id, completedMilestones, currentMilestoneId, retired || isRetired, keys, stage, targetKey, module);
    }

    public ProgressionSnapshot withOpenStage(int stage) {
        return new ProgressionSnapshot(id, completedMilestones, currentMilestoneId, retired, completedKeys, stage, targetKey, module);
    }

    /** Dropped when it is not the open stage's: only that module counts. */
    public ProgressionSnapshot withModule(@Nullable StageModule stageModule) {
        return new ProgressionSnapshot(id, completedMilestones, currentMilestoneId, retired, completedKeys, openStage, targetKey, stageModule);
    }

    /** The row id is dropped, as only the website can tell it: the next refresh reads it. */
    public ProgressionSnapshot withTarget(@Nullable String milestoneKey) {
        return new ProgressionSnapshot(id, completedMilestones, null, retired, completedKeys, openStage, milestoneKey, module);
    }

    /** The same progression, with the key of the target {@code currentMilestoneId} already names. */
    public ProgressionSnapshot withTargetKey(@Nullable String milestoneKey) {
        return new ProgressionSnapshot(id, completedMilestones, currentMilestoneId, retired, completedKeys, openStage, milestoneKey, module);
    }

    /** True while the team has a target it has not delivered yet. */
    public boolean hasOpenTarget() {
        boolean done = targetKey != null && isCompleted(targetKey) || currentMilestoneId != null && isCompleted(currentMilestoneId);
        return !done && (targetKey != null || currentMilestoneId != null);
    }
}
