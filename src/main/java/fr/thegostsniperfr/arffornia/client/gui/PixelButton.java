package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** An {@link ArfButton} labelled in Minecraft's own font. */
public class PixelButton extends ArfButton {
    private final ArfKit.Variant variant;

    public PixelButton(int x, int y, int width, int height, Component label, ArfKit.Variant variant, Consumer<ArfButton> action) {
        super(x, y, width, height, label, variant, action);
        this.variant = variant;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int colour = ArfKit.buttonPlate(g, getX(), getY(), width, height, getMessage(), variant, isHoveredOrFocused(), active);
        PixelText.centred(g, PixelText.fit(getMessage(), width - 4), getX(), getY(), width, height, colour);
    }
}
