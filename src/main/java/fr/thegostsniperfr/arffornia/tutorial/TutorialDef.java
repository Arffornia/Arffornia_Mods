package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One tutorial file, {@code data/<namespace>/arffornia_tutorial/<id>.json}, after validation. {@code preview} is the film
 * of its plot, a {@code camera_tour} that plays by itself the first time a player starts the tutorial, then from the menu; no step plays it.
 */
public record TutorialDef(ResourceLocation id, int version, TutorialText title, double minutes, TutorialSpace space, JsonArray requires,
                          List<RewardEntry> rewards, List<TutorialStep> steps, @Nullable TutorialAction preview) {
    public static final String FORMAT = "arffornia.tutorial/1";

    public int indexOf(String stepId) {
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).id().equals(stepId)) {
                return i;
            }
        }
        return -1;
    }

    public String key() {
        return id.toString();
    }
}
