package fr.thegostsniperfr.arffornia.shop;

import java.util.List;
import java.util.Map;

/**
 * A reward waiting on the website for a player, with its parsed entries. {@code announce} marks a reward to
 * tell the whole server about, and {@code label} is its name by language code ("en", "fr").
 */
public record PendingReward(long id, String source, List<RewardEntry> contents, boolean announce, Map<String, String> label) {
    private static final String SOURCE_PATH_LEVEL = "path_level";
    private static final String SOURCE_TUTORIAL = "tutorial";

    public PendingReward(long id, String source, List<RewardEntry> contents) {
        this(id, source, contents, false, Map.of());
    }

    /** The tour gives these items itself: the website's copy is only closed, by {@code PathsClient.tourDone}. */
    public boolean isGivenByTheGame() {
        return source.equals(SOURCE_TUTORIAL);
    }

    /** A kit of the player paths or of the tour, earned by playing rather than bought. */
    public boolean isEarnedKit() {
        return source.equals(SOURCE_PATH_LEVEL) || source.equals(SOURCE_TUTORIAL);
    }

    public boolean isFullySupported() {
        return !contents.isEmpty() && contents.stream().noneMatch(e -> e instanceof RewardEntry.Unsupported);
    }
}
