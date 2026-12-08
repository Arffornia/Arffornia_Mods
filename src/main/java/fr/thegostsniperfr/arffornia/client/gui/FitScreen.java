package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A kit screen drawn at its {@link FitScale}: {@link #width} and {@link #height} are in fitted pixels, the pose is
 * scaled while rendering and mouse positions are converted before they reach the screen. Subclasses draw and handle
 * input in the {@code fit*} methods, which receive fitted coordinates.
 */
public abstract class FitScreen extends Screen {
    private float fit = 1;

    protected FitScreen(Component title) {
        super(title);
    }

    /** The smallest size, in GUI pixels, at which the screen shows everything without cutting a label. */
    protected abstract int naturalWidth();

    protected abstract int naturalHeight();

    /**
     * The height that shows a scrolled list whole, or 0. The screen draws smaller to show it when that keeps at least
     * {@link #MIN_CONTENT_PIXEL_SCALE} physical pixels per GUI pixel; past that the list scrolls.
     */
    protected int contentHeight() {
        return 0;
    }

    public static final int MIN_CONTENT_PIXEL_SCALE = 2;

    private float chooseFit() {
        float base = FitScale.of(naturalWidth(), naturalHeight());
        int content = contentHeight();
        if (content <= naturalHeight()) {
            return base;
        }
        float whole = FitScale.of(naturalWidth(), content);
        double guiScale = minecraft.getWindow().getGuiScale();
        int wholeH = (int) Math.ceil(content * whole * guiScale);
        return wholeH <= minecraft.getWindow().getHeight() && whole * guiScale >= MIN_CONTENT_PIXEL_SCALE ? Math.min(base, whole) : base;
    }

    /** Call first in {@code init()}. */
    protected void fitInit() {
        fit = chooseFit();
        width = Math.round(minecraft.getWindow().getGuiScaledWidth() / fit);
        height = Math.round(minecraft.getWindow().getGuiScaledHeight() / fit);
    }

    public float fitScale() {
        return fit;
    }

    /** The drawn panel, in fitted px: toasts keep clear of it. */
    protected abstract ToastClearance.Area panel();

    public ToastClearance.Area toastKeepOut() {
        ToastClearance.Area p = panel();
        return new ToastClearance.Area(p.x() * fit, p.y() * fit, p.w() * fit, p.h() * fit);
    }

    @Override
    public final void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (chooseFit() < fit) {
            rebuildWidgets();
        }
        g.pose().pushPose();
        g.pose().scale(fit, fit, 1);
        FitScale.enter(fit);
        try {
            fitRender(g, (int) (mouseX / fit), (int) (mouseY / fit), partialTick);
        } finally {
            FitScale.exit();
            g.pose().popPose();
        }
    }

    /** {@link #render} in fitted pixels. */
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        return fitClicked(mouseX / fit, mouseY / fit, button);
    }

    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public final boolean mouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX / fit, mouseY / fit, button);
    }

    @Override
    public final boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(mouseX / fit, mouseY / fit, button, dragX / fit, dragY / fit);
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return fitScrolled(mouseX / fit, mouseY / fit, scrollX, scrollY);
    }

    protected boolean fitScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public final void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX / fit, mouseY / fit);
    }
}
