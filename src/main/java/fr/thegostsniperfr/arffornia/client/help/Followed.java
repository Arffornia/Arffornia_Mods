package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * What the player picked in "What now?" or on their path: the goal line keeps it on screen once its page is closed, and
 * the help key shows it first, to read it again or drop it. One at a time, until dropped, replaced or, for a quest, done.
 *
 * @param how what to do, in a sentence, or null when only the page says it
 */
public record Followed(Component title, @Nullable Component how, Show show, String arg) {
    @Nullable
    private static Followed current;

    @Nullable
    public static Followed current() {
        return current;
    }

    public static void follow(@Nullable Followed picked) {
        current = picked;
    }

    public static void questDone(Component quest) {
        if (current != null && current.show == Show.PATHS && current.title.getString().equals(quest.getString())) {
            current = null;
        }
    }

    /** Whether closing what {@code show} opens leaves the player something to do: a menu, a list or the goals page do not. */
    static boolean isToBeDone(Show show, String arg) {
        return switch (show) {
            case GUIDE, RECIPE -> true;
            case PATHS -> !arg.isEmpty();
            case GOALS, TUTORIAL, PLACE, WORLD -> false;
        };
    }
}
