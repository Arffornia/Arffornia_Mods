package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

/**
 * The tutorial keys of spec 023, rebindable in Controls; defaults in {@link TutorialKeyDefaults}.
 */
public final class TutorialKeys {
    public static final String CATEGORY = "key.category.arffornia";
    public static final KeyMapping MENU = new KeyMapping("key.arffornia.tutorial_menu", KeyConflictContext.IN_GAME, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, TutorialKeyDefaults.MENU_KEY, CATEGORY);
    public static final KeyMapping HINT = new KeyMapping("key.arffornia.tutorial_hint", KeyConflictContext.IN_GAME, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, TutorialKeyDefaults.HINT_KEY, CATEGORY);
    /** "What now?", at any time; one key without a modifier, free in the pack. */
    public static final KeyMapping HELP = new KeyMapping("key.arffornia.help", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            TutorialKeyDefaults.HELP_KEY, CATEGORY);
    /** Holding {@link #HINT} this long skips the step; a shorter press toggles the compact tracker. */
    public static final int HOLD_TO_SKIP_TICKS = 20;

    private TutorialKeys() {
    }
}
