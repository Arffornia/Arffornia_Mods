package fr.thegostsniperfr.arffornia.client.defaults;

import com.yamikhal.playeremotes.client.PlayerEmotesClient;
import com.yamikhal.playeremotes.client.config.EmoteConfig;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Fills the first page of the PlayerEmotes wheel, which ships empty, unless the player already put an emote on it. */
final class EmoteWheelDefault {
    /** Clockwise from the top slot. Solo emotes only: the two-player ones need a partner to accept. */
    static final List<String> WHEEL = List.of(
            "wave", "clap", "laugh", "robot_dance", "sit_rest", "bow", "facepalm", "jotaro_point");

    private EmoteWheelDefault() {
    }

    static void apply() {
        EmoteConfig config = PlayerEmotesClient.config();
        for (int page = 0; page < EmoteConfig.PAGES; page++) {
            for (int slot = 0; slot < EmoteConfig.SLOTS; slot++) {
                if (config.wheelSlot(page, slot) != null) {
                    return;
                }
            }
        }
        for (int slot = 0; slot < WHEEL.size(); slot++) {
            config.setWheelSlot(0, slot, ResourceLocation.fromNamespaceAndPath("playeremotes", WHEEL.get(slot)));
        }
        config.save();
        Arffornia.LOGGER.info("Mod setting defaults: emote wheel filled ({})", String.join(", ", WHEEL));
    }
}
