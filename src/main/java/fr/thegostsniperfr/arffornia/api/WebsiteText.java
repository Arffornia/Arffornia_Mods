package fr.thegostsniperfr.arffornia.api;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Text the website already translated, fetched in the reader's game language (see {@link ApiText}): shown as is,
 * since it has no lang key. Callers must have fetched it, or picked it from a per-language map, for that reader.
 */
public final class WebsiteText {
    private WebsiteText() {
    }

    public static MutableComponent of(String translatedText) {
        return Component.literal(translatedText);
    }
}
