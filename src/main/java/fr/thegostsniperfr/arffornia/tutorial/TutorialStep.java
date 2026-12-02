package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A step of a tutorial. {@code skipIf} are conditions that, when they hold as the step starts, mark it done at once
 * (a team that already has a Space Elevator skips crafting one). {@code category} and {@code priority} are for tips.
 */
public record TutorialStep(String id, TutorialText objective, @Nullable TutorialText hint, boolean checkpoint, String category,
                           Priority priority, List<TutorialAction> onEnter, CompleteWhen completeWhen, List<TutorialAction> onComplete,
                           List<TutorialAction> solution, JsonArray skipIf) {
    public enum Priority {
        HIGH,
        NORMAL
    }
}
