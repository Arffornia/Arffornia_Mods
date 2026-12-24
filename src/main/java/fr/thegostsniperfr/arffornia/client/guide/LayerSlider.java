package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;

/** Shows a machine up to one of its layers: the lowest at the bottom, the whole machine at the top. */
final class LayerSlider extends AbstractWidget {
    static final int WIDTH = 34;
    static final int HEIGHT = 92;
    private static final int TITLE_H = 13;
    private static final int KNOB_H = 15;
    private static final int RAIL = 4;

    private final int layers;
    private final IntConsumer action;
    /** From 1, the lowest layer, to one more than there are layers, the whole machine. */
    private int step;

    /** @param layer the layer shown, 0 for the whole machine */
    LayerSlider(int x, int y, int layers, int layer, IntConsumer action) {
        super(x, y, WIDTH, HEIGHT, Component.translatable("gui.arffornia.guide.layers"));
        this.layers = layers;
        this.action = action;
        step = layer == 0 ? layers + 1 : layer;
    }

    private void show(int step) {
        int wanted = Mth.clamp(step, 1, layers + 1);
        if (wanted != this.step) {
            this.step = wanted;
            action.accept(wanted > layers ? 0 : wanted);
        }
    }

    private float top() {
        return getY() + TITLE_H + KNOB_H / 2F;
    }

    private float bottom() {
        return getY() + HEIGHT - KNOB_H / 2F;
    }

    private float at(int step) {
        return bottom() - (bottom() - top()) * (step - 1) / layers;
    }

    private void point(double mouseY) {
        show(1 + (int) Math.round((bottom() - mouseY) / (bottom() - top()) * layers));
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float centre = getX() + WIDTH / 2F;
        ArfKit.text(g, getMessage(), ArfKit.Font.TEXT, ArfKit.CAPTION, centre, getY(), MachineSheetScreen.QUIET, TutorialPaint.Align.CENTER);
        float knob = ArfKit.pixel(at(step));
        ArfPlate.box(g, ArfKit.pixel(centre - RAIL / 2F), top(), RAIL, bottom() - top(), ArfPlate.KEY_EDGE, ArfPlate.GAUGE_WELL);
        ArfKit.stroke(g, ArfPlate.GAUGE, centre, knob, centre, bottom() - 1, RAIL - 2);
        for (int mark = 1; mark <= layers + 1; mark++) {
            float y = ArfKit.pixel(at(mark));
            ArfKit.stroke(g, ArfPlate.KEY_EDGE, centre + RAIL, y, centre + RAIL + 3, y, 1);
        }
        Component value = step > layers ? Component.translatable("gui.arffornia.guide.layers.all") : Component.translatable("gui.arffornia.guide.held_of", step, layers);
        float width = Math.max(26, ArfKit.width(value, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION) + 8);
        float left = ArfKit.pixel(centre - width / 2);
        ArfPlate.button(g, left, ArfKit.pixel(knob - KNOB_H / 2F), width, KNOB_H, value, step <= layers, isHoveredOrFocused());
        GuiLint.box(g, "button", left, knob - KNOB_H / 2F, width, KNOB_H, ArfPlate.KEY_EDGE, 0, value.getString(), true);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        point(mouseY);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        point(mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        show(step + (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        int up = key == GLFW.GLFW_KEY_UP ? 1 : key == GLFW.GLFW_KEY_DOWN ? -1 : 0;
        if (up == 0) {
            return false;
        }
        show(step + up);
        return true;
    }

    @Override
    public void playDownSound(SoundManager sounds) {
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
