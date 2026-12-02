package fr.thegostsniperfr.arffornia.client.tutorial;

import org.jetbrains.annotations.Nullable;

/** A screen whose parts a tutorial step can outline by id (spec 023 {@code highlight} {@code widget}). */
public interface TutorialWidgetHost {
    /** {x, y, width, height} of the widget in screen GUI pixels, or null when this screen has none by that id. */
    @Nullable
    int[] tutorialWidget(String id);
}
