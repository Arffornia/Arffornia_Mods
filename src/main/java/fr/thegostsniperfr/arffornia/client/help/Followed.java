package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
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

    /** What is picked, without the amounts of the moment: they go wrong with the next item gathered. */
    public static Followed picked(Component title, @Nullable Component how, Show show, String arg) {
        return title.getContents() instanceof TranslatableContents counted && counted.getKey().equals("gui.arffornia.next.get_item") && counted.getArgs()[1] instanceof Component item
                ? new Followed(item, null, show, arg) : new Followed(title, how, show, arg);
    }

    boolean isSameAs(Component otherTitle, Show otherShow, String otherArg) {
        return title.getString().equals(otherTitle.getString()) || show == otherShow && show == Show.RECIPE && arg.equals(otherArg);
    }

    public static void questDone(Component quest) {
        if (current != null && current.show == Show.PATHS && current.title.getString().equals(quest.getString())) {
            current = null;
        }
    }

    /** Whether closing what {@code show} opens leaves the player something to do: a menu, a list or the goals page do not. */
    public static boolean isToBeDone(Show show, String arg) {
        return switch (show) {
            case GUIDE, RECIPE -> true;
            case PATHS -> !arg.isEmpty();
            case GOALS, TUTORIAL, PLACE, WORLD -> false;
        };
    }
}
