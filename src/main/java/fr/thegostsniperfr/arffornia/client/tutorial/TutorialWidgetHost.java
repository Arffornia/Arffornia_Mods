package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A screen whose parts a tutorial step can outline by id (spec 023 {@code highlight} {@code widget}). */
public interface TutorialWidgetHost {
    /** What the player does now toward a widget: where, as {x, y, width, height} boxes in GUI pixels, and in words. */
    record Guidance(List<int[]> boxes, @Nullable Component hint) {
        public static final Guidance NONE = new Guidance(List.of(), null);
    }

    /** {x, y, width, height} of the widget in screen GUI pixels, or null when this screen has none by that id. */
    @Nullable
    int[] tutorialWidget(String id);

    /**
     * Outlines the widget only while it answers a click, and before that what has to be done first. {@code milestone}
     * is the goal the step waits for, when it waits for one.
     */
    Guidance tutorialGuidance(String id, @Nullable String milestone);
}
