package fr.thegostsniperfr.arffornia.tutorial;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The player attachment {@code arffornia:tutorials} (spec 023 State per player), saved with the player data.
 *
 * @param tutorials     progress by tutorial id
 * @param savedInventory what the player had before entering a plot, while they are in one (or on the way home)
 * @param tipsSeen      {@code <tutorial>/<step>} of the tips already shown
 * @param tipsLog       the last {@link #TIPS_LOG_SIZE} tips shown, newest last, for the tips log
 * @param tipCategories categories switched on or off; a category not listed is on
 * @param welcomeChoice empty before the welcome card was sent, {@code shown} until it is answered, then the choice
 * @param chipUntil     the play time, in ticks, until which the Tutorial chip shows; {@code Long.MAX_VALUE} until the player starts a tutorial or closes it, then 0
 * @param lastTipAt     when the last tip was shown, epoch millis, for the pace of normal tips
 */
public record TutorialState(Map<String, TutorialProgress> tutorials, Optional<SavedInventory> savedInventory, List<String> tipsSeen,
                            List<String> tipsLog, Map<String, Boolean> tipCategories, String welcomeChoice, long chipUntil, long lastTipAt) {
    public static final int TIPS_LOG_SIZE = 20;
    public static final TutorialState EMPTY = new TutorialState(Map.of(), Optional.empty(), List.of(), List.of(), Map.of(), "", 0, 0);

    public static final Codec<TutorialState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, TutorialProgress.CODEC).optionalFieldOf("tutorials", Map.of()).forGetter(TutorialState::tutorials),
            CompoundTag.CODEC.xmap(SavedInventory::new, SavedInventory::tag).optionalFieldOf("saved_inventory").forGetter(TutorialState::savedInventory),
            Codec.STRING.listOf().optionalFieldOf("tips_seen", List.of()).forGetter(TutorialState::tipsSeen),
            Codec.STRING.listOf().optionalFieldOf("tips_log", List.of()).forGetter(TutorialState::tipsLog),
            Codec.unboundedMap(Codec.STRING, Codec.BOOL).optionalFieldOf("tip_categories", Map.of()).forGetter(TutorialState::tipCategories),
            Codec.STRING.optionalFieldOf("welcome_choice", "").forGetter(TutorialState::welcomeChoice),
            Codec.LONG.optionalFieldOf("chip_until", 0L).forGetter(TutorialState::chipUntil),
            Codec.LONG.optionalFieldOf("last_tip_at", 0L).forGetter(TutorialState::lastTipAt)
    ).apply(instance, TutorialState::new));

    public TutorialProgress progress(String tutorialId) {
        return tutorials.getOrDefault(tutorialId, TutorialProgress.NOT_STARTED);
    }

    public TutorialState with(String tutorialId, TutorialProgress progress) {
        Map<String, TutorialProgress> next = new HashMap<>(tutorials);
        next.put(tutorialId, progress);
        return new TutorialState(Map.copyOf(next), savedInventory, tipsSeen, tipsLog, tipCategories, welcomeChoice, chipUntil, lastTipAt);
    }

    public TutorialState withSaved(Optional<SavedInventory> saved) {
        return new TutorialState(tutorials, saved, tipsSeen, tipsLog, tipCategories, welcomeChoice, chipUntil, lastTipAt);
    }

    public boolean tipSeen(String tipKey) {
        return tipsSeen.contains(tipKey);
    }

    public boolean categoryOn(String category) {
        return tipCategories.getOrDefault(category, true);
    }

    public TutorialState withTipShown(String tipKey, long now) {
        List<String> seen = new ArrayList<>(tipsSeen);
        if (!seen.contains(tipKey)) {
            seen.add(tipKey);
        }
        List<String> log = new ArrayList<>(tipsLog);
        log.remove(tipKey);
        log.add(tipKey);
        while (log.size() > TIPS_LOG_SIZE) {
            log.removeFirst();
        }
        return new TutorialState(tutorials, savedInventory, List.copyOf(seen), List.copyOf(log), tipCategories, welcomeChoice, chipUntil, now);
    }

    public TutorialState withCategory(String category, boolean on) {
        Map<String, Boolean> next = new HashMap<>(tipCategories);
        next.put(category, on);
        return new TutorialState(tutorials, savedInventory, tipsSeen, tipsLog, Map.copyOf(next), welcomeChoice, chipUntil, lastTipAt);
    }

    public TutorialState withWelcome(String choice, long chipUntilPlayTicks) {
        return new TutorialState(tutorials, savedInventory, tipsSeen, tipsLog, tipCategories, choice, chipUntilPlayTicks, lastTipAt);
    }

    public TutorialState withChipUntil(long chipUntilPlayTicks) {
        return withWelcome(welcomeChoice, chipUntilPlayTicks);
    }

    /**
     * {@code /arffornia admin reset}: as on a first join (no tutorial, tip, tip switch, welcome answer or chip), rewards
     * included. A saved inventory stays: it is the player's own items, given back when they leave a plot.
     */
    public TutorialState firstJoin() {
        return new TutorialState(Map.of(), savedInventory, List.of(), List.of(), Map.of(), "", 0, 0);
    }

    /** {@code /tutorial admin reset}: one tutorial, or all of them and the tips when {@code tutorialId} is null. */
    public TutorialState reset(@org.jetbrains.annotations.Nullable String tutorialId, boolean clearRewards) {
        Map<String, TutorialProgress> next = new HashMap<>(tutorials);
        next.replaceAll((id, progress) -> tutorialId == null || tutorialId.equals(id) ? progress.reset(clearRewards) : progress);
        return tutorialId == null
                ? new TutorialState(Map.copyOf(next), savedInventory, List.of(), List.of(), tipCategories, welcomeChoice, chipUntil, 0)
                : new TutorialState(Map.copyOf(next), savedInventory, tipsSeen, tipsLog, tipCategories, welcomeChoice, chipUntil, lastTipAt);
    }
}
