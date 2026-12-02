package fr.thegostsniperfr.arffornia.client.tutorial;

import com.google.gson.JsonElement;
import fr.thegostsniperfr.arffornia.tutorial.TutorialFormatException;
import fr.thegostsniperfr.arffornia.tutorial.TutorialParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** A text argument of a client action, a lang key or {@code {en, fr}}, in the client's language with its placeholders. */
final class TutorialTexts {
    private TutorialTexts() {
    }

    static Component text(JsonElement element) {
        try {
            return KeyText.expand(TutorialParser.text(element, "text").render(Minecraft.getInstance().options.languageCode));
        } catch (TutorialFormatException e) {
            return Component.empty();
        }
    }
}
