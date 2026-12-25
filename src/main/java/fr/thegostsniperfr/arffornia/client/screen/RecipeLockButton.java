package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Which recipe a machine makes: "Auto", or the part it is locked on beside the cross that clears it. */
class RecipeLockButton extends AbstractButton {
    static final int W = 33;
    static final int H = 20;
    private static final Component CLEAR = Component.translatable("gui.arffornia.machine.recipe.clear");
    private final Runnable action;
    private boolean isLocked;
    private ItemStack part = ItemStack.EMPTY;

    RecipeLockButton(int x, int y, Runnable action) {
        super(x, y, W, H, Component.translatable("gui.arffornia.machine.recipe.auto"));
        this.action = action;
    }

    void show(boolean isLocked, ItemStack part) {
        this.isLocked = isLocked;
        this.part = part;
        setMessage(!isLocked ? Component.translatable("gui.arffornia.machine.recipe.auto")
                : part.isEmpty() ? Component.translatable("gui.arffornia.machine.recipe.gone") : Component.translatable("gui.arffornia.machine.recipe.only", part.getHoverName()));
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!isLocked) {
            ArfKit.button(g, getX(), getY(), width, height, getMessage(), ArfKit.Variant.SECONDARY, isHoveredOrFocused(), active);
            return;
        }
        int text = ArfKit.buttonPlate(g, getX(), getY(), width, height, CLEAR, ArfKit.Variant.SECONDARY, isHoveredOrFocused(), active);
        if (!part.isEmpty()) {
            g.renderItem(part, getX() + 3, getY() + 2);
        }
        ArfKit.centredText(g, CLEAR, ArfKit.Font.UI, ArfKit.BODY, getX() + width - 7, getY(), height, isHoveredOrFocused() ? ArfTokens.ACCENT_TEXT : text, TutorialPaint.Align.CENTER);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
