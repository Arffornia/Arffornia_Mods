package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * A player text of a tutorial: a lang key, or the {@code {en, fr}} free text an admin may write in a datapack
 * (ADR 0014), English as fallback.
 */
public record TutorialText(@Nullable String key, Map<String, String> literal) {
    public static TutorialText key(String key) {
        return new TutorialText(key, Map.of());
    }

    public Component render(@Nullable String language) {
        if (key != null) {
            return Component.translatable(key);
        }
        String code = language == null ? "en" : language.toLowerCase(java.util.Locale.ROOT);
        String picked = literal.get(code.length() > 2 ? code.substring(0, 2) : code);
        return WebsiteText.of(picked != null ? picked : literal.getOrDefault("en", ""));
    }
}
