package fr.thegostsniperfr.arffornia.client.tutorial;

import org.lwjgl.glfw.GLFW;

/**
 * Default bindings of the tutorial keys, as {@code options.txt} writes them, checked against the pack's bindings
 * ({@code tools/keys/dump.sh}, {@code TutorialKeyDefaultsTest}).
 */
public final class TutorialKeyDefaults {
    public static final int MENU_KEY = GLFW.GLFW_KEY_U;
    public static final String MENU = "key.keyboard.u";
    public static final int HINT_KEY = GLFW.GLFW_KEY_H;
    public static final String HINT = "key.keyboard.h";
    public static final int HELP_KEY = GLFW.GLFW_KEY_F8;
    public static final String HELP = "key.keyboard.f8";
    /** Both use Ctrl: {@code U} and {@code H} alone are taken by JEI, PneumaticCraft, Mekanism, Building Gadgets and others. */
    public static final String MODIFIER = "CONTROL";

    private TutorialKeyDefaults() {
    }
}
