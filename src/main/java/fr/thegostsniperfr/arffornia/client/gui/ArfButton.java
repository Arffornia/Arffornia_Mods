package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** A vanilla widget (focus, narration, keyboard) drawn as an {@link ArfKit#button}. */
public class ArfButton extends AbstractButton {
    private final ArfKit.Variant variant;
    private final Consumer<ArfButton> action;

    public ArfButton(int x, int y, int width, int height, Component label, ArfKit.Variant variant, Consumer<ArfButton> action) {
        super(x, y, width, height, label);
        this.variant = variant;
        this.action = action;
    }

    @Override
    public void onPress() {
        action.accept(this);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ArfKit.button(g, getX(), getY(), width, height, getMessage(), variant, isHoveredOrFocused(), active);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
