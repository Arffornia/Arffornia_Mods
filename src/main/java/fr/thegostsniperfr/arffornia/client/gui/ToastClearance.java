package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Toasts sit top right, where a container screen at a large GUI scale has its buttons and slots (#159). While a screen
 * is open, one of our toasts that would cover its panel or a control moves under them, else to the left edge, else
 * waits for the screen to close.
 */
public final class ToastClearance {
    private static final int GAP = 2;

    private ToastClearance() {
    }

    /** The box toasts must stay out of, in GUI px. */
    public record Area(float x, float y, float w, float h) {
        boolean overlaps(float ox, float oy, float ow, float oh) {
            return ox < x + w && ox + ow > x && oy < y + h && oy + oh > y;
        }
    }

    /**
     * Moves the pose of a {@code w} x {@code h} toast clear of the open screen; false when no place fits, and the toast
     * must draw nothing this frame. The toast component's slide and stacking offsets are kept.
     */
    public static boolean place(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        Area area = mc.screen == null ? null : keepOut(mc.screen);
        if (area == null) {
            return true;
        }
        Vector3f corner = g.pose().last().pose().transformPosition(new Vector3f());
        float settledX = g.guiWidth() - w;
        float y = corner.y();
        if (!area.overlaps(settledX, y, w, h)) {
            return true;
        }
        float belowY = area.y() + area.h() + GAP + y;
        if (belowY + h <= g.guiHeight()) {
            // Centred under the panel: the strip beside a container screen is JEI's item list.
            float belowX = Math.clamp(area.x() + (area.w() - w) / 2, 0, g.guiWidth() - w);
            g.pose().translate(belowX - settledX, belowY - y, 0);
            return true;
        }
        if (area.x() - 2 * GAP >= w) {
            g.pose().translate(GAP - settledX, 0, 0);
            return true;
        }
        return false;
    }

    /** The container panel and every visible widget of the screen; null when it has neither. */
    @Nullable
    public static Area keepOut(Screen screen) {
        float x0 = Float.MAX_VALUE;
        float y0 = Float.MAX_VALUE;
        float x1 = -Float.MAX_VALUE;
        float y1 = -Float.MAX_VALUE;
        if (screen instanceof AbstractContainerScreen<?> container) {
            x0 = container.getGuiLeft();
            y0 = container.getGuiTop();
            x1 = x0 + container.getXSize();
            y1 = y0 + container.getYSize();
        }
        float fit = screen instanceof FitScreen fitted ? fitted.fitScale() : 1;
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.visible) {
                x0 = Math.min(x0, widget.getX() * fit);
                y0 = Math.min(y0, widget.getY() * fit);
                x1 = Math.max(x1, (widget.getX() + widget.getWidth()) * fit);
                y1 = Math.max(y1, (widget.getY() + widget.getHeight()) * fit);
            }
        }
        return x1 < x0 ? null : new Area(x0, y0, x1 - x0, y1 - y0);
    }
}
