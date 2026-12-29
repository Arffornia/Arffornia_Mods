package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.web.WebProgressionScreen;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Toasts sit top right, where a container screen at a large GUI scale has its buttons and slots (#159). While a screen
 * is open, one of our toasts that would cover its panel or a control moves under them, else to the left edge, else
 * waits for the screen to close.
 */
public final class ToastClearance {
    private static final int GAP = 2;
    /** The part of the window's height, from the top, where a toast beside the tracker leaves the crosshair free. */
    private static final float CROSSHAIR_CLEAR = 0.3f;

    /** The toasts already placed in the frame being drawn, so two moved toasts never land on each other. */
    private static final List<Area> PLACED = new ArrayList<>();
    @Nullable
    private static GuiGraphics frame;
    /** When {@link #frame} began. */
    private static long frameAt;
    private static final long KEPT_MS = 250;
    private static boolean slidingThisFrame;
    private static boolean sliding;

    private ToastClearance() {
    }

    /** A box in GUI px. */
    public record Area(float x, float y, float w, float h) {
        public boolean overlaps(Area o) {
            return o.x < x + w && o.x + o.w > x && o.y < y + h && o.y + o.h > y;
        }
    }

    /**
     * Moves the pose of a {@code w} x {@code h} toast clear of the open screen; false when no place fits, and the toast
     * must draw nothing this frame. The toast component's slide and stacking offsets are kept.
     */
    public static boolean place(GuiGraphics g, int w, int h) {
        if (frame != g) {
            frame = g;
            frameAt = Util.getMillis();
            PLACED.clear();
            sliding = slidingThisFrame;
            slidingThisFrame = false;
        }
        Minecraft mc = Minecraft.getInstance();
        // The graph fills the window with a page whose controls are not widgets.
        if (mc.screen instanceof WebProgressionScreen || StageTitle.isUp()) {
            return held(g);
        }
        Area keepOut = mc.screen == null ? null : keepOut(mc.screen);
        Vector3f corner = g.pose().last().pose().transformPosition(new Vector3f());
        float settledX = g.guiWidth() - w;
        float slide = corner.x() - settledX;
        float y = corner.y();
        slidingThisFrame |= Math.abs(slide) > 0.01F;
        Area spot = new Area(settledX, y, w, h);
        float dx = 0;
        float dy = 0;
        if (keepOut != null && keepOut.overlaps(spot)) {
            float belowY = keepOut.y() + keepOut.h() + GAP + y;
            if (belowY + h <= g.guiHeight()) {
                // Centred under the panel: the strip beside a container screen is JEI's item list.
                float belowX = Math.clamp(keepOut.x() + (keepOut.w() - w) / 2, 0, g.guiWidth() - w);
                spot = new Area(belowX, belowY, w, h);
                dx = belowX - settledX;
                dy = belowY - y;
            } else if (keepOut.x() - 2 * GAP >= w) {
                spot = new Area(GAP, y, w, h);
                // Mirrored slide: from the left edge the toast comes in from the left, never across the screen.
                dx = GAP - settledX - 2 * slide;
            } else {
                return held(g);
            }
        }
        Area tracker = TutorialHud.trackerArea();
        if (tracker != null && tracker.overlaps(spot)) {
            // A toast keeps the slot it got under an earlier one: too low there, it takes the top once that one is gone.
            float top = y + h > g.guiHeight() * CROSSHAIR_CLEAR ? 0 : y;
            Area beside = new Area(tracker.x() - GAP - w, top, w, h);
            if (dx != 0 || dy != 0 || beside.x() < 0 || top + h > g.guiHeight() * CROSSHAIR_CLEAR || keepOut != null && keepOut.overlaps(beside)) {
                return held(g);
            }
            dy = top - y;
            spot = beside;
            // No slide: it would cross the tracker.
            dx = beside.x() - corner.x();
        }
        for (Area other : PLACED) {
            if (other.overlaps(spot)) {
                return held(g);
            }
        }
        PLACED.add(spot);
        // TTF glyphs are sampled unfiltered: a toast centred under a panel must start on a physical pixel edge.
        double scale = mc.getWindow().getGuiScale();
        dx = (float) (Math.round((corner.x() + dx) * scale) / scale - corner.x());
        dy = (float) (Math.round((y + dy) * scale) / scale - y);
        g.pose().translate(dx, dy, 0);
        GuiLint.box(g, "toast", 0, 0, w, h, 0, 0, "", false);
        return true;
    }

    /** Whether a card stands over {@code hud}, which must then wait for it to go: half a sentence under a card is no help. */
    public static boolean covers(Area hud) {
        return covers(PLACED, Util.getMillis() - frameAt, hud);
    }

    /** {@code age}: how long ago the toasts were {@code placed}; they are only placed again while there are some. */
    static boolean covers(List<Area> placed, long age, Area hud) {
        return age < KEPT_MS && placed.stream().anyMatch(hud::overlaps);
    }

    /** The x at which {@code hud} is clear of the cards: its own, or further left when one would lie over it. */
    public static float besideCards(Area hud) {
        return besideCards(PLACED, Util.getMillis() - frameAt, hud);
    }

    static float besideCards(List<Area> placed, long age, Area hud) {
        return !covers(placed, age, hud) ? hud.x() : (float) Math.max(0, placed.stream().filter(hud::overlaps).mapToDouble(Area::x).min().orElseThrow() - GAP - hud.w());
    }

    /** Whether a toast is sliding in or out; false once the last toast is gone, when no frame places any. */
    public static boolean sliding() {
        return sliding && Util.getMillis() - frameAt < KEPT_MS;
    }

    /** Records a toast that waits this frame, drawing nothing; returns false so the caller skips its draw. */
    public static boolean held(GuiGraphics g) {
        GuiLint.box(g, "toast_held", 0, 0, 1, 1, 0, 0, "", false);
        return false;
    }

    /** The container panel or the fitted screen's panel, and every visible widget; null when the screen has none. */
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
        float fit = 1;
        if (screen instanceof FitScreen fitted) {
            fit = fitted.fitScale();
            Area panel = fitted.toastKeepOut();
            x0 = Math.min(x0, panel.x());
            y0 = Math.min(y0, panel.y());
            x1 = Math.max(x1, panel.x() + panel.w());
            y1 = Math.max(y1, panel.y() + panel.h());
        }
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
