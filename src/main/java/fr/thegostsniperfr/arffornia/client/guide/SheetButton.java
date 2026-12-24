package fr.thegostsniperfr.arffornia.client.guide;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/** A control of the sheet: its face draws it, the widget brings the click, the keyboard focus and the narration. */
final class SheetButton extends AbstractButton {
    @FunctionalInterface
    interface Face {
        void draw(GuiGraphics g, SheetButton button, boolean isLit);
    }

    enum TipSide { ABOVE, LEFT, RIGHT }

    private final Face face;
    private final Runnable action;
    @Nullable
    private Component tip;
    private TipSide tipSide = TipSide.ABOVE;
    @Nullable
    private Block block;

    SheetButton(int x, int y, int width, int height, Component label, Face face, Runnable action) {
        super(x, y, width, height, label);
        this.face = face;
        this.action = action;
    }

    SheetButton tip(Component tip, TipSide side) {
        this.tip = tip;
        tipSide = side;
        return this;
    }

    /** The block lit in the 3D view while the mouse or the focus is on this control. */
    SheetButton lights(Block block) {
        this.block = block;
        return this;
    }

    @Nullable
    Component tip() {
        return tip;
    }

    TipSide tipSide() {
        return tipSide;
    }

    @Nullable
    Block block() {
        return block;
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        face.draw(g, this, isHoveredOrFocused());
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
