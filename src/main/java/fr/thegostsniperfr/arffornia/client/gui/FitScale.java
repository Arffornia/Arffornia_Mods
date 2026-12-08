package fr.thegostsniperfr.arffornia.client.gui;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

/**
 * The scale a kit screen is drawn at: when its natural size does not fit the window at the player's GUI scale, the
 * largest smaller whole scale where it does, like vanilla's auto scale. Whole scales keep TTF text and pixel art sharp;
 * squeezing the layout instead would cut labels.
 */
public final class FitScale {
    private static float active = 1;

    private FitScale() {
    }

    /** Physical pixels per GUI pixel in what is being drawn now: text tiers and pixel snapping follow it. */
    public static double pixelScale() {
        return Minecraft.getInstance().getWindow().getGuiScale() * active;
    }

    /** Marks a fitted draw (a {@link FitScreen} frame or the HUD); {@link #exit} ends it. */
    public static void enter(float fit) {
        active = fit;
    }

    public static void exit() {
        active = 1;
    }

    /** Factor from the player's GUI pixels to the fitted ones (1 when the content fits). */
    public static float of(int naturalWidth, int naturalHeight) {
        Window window = Minecraft.getInstance().getWindow();
        return of(naturalWidth, naturalHeight, window.getWidth(), window.getHeight());
    }

    public static float of(int naturalWidth, int naturalHeight, int windowWidth, int windowHeight) {
        int current = Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
        int scale = current;
        while (scale > 1 && (naturalWidth * scale > windowWidth || naturalHeight * scale > windowHeight)) {
            scale--;
        }
        return scale / (float) current;
    }
}
