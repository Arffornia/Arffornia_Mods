package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

/** A container screen whose slots are {@link ArfKit#slot}: the light under the mouse fills the slot up to its border. */
public abstract class KitContainerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    protected KitContainerScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics g, Slot slot, int mouseX, int mouseY, float partialTick) {
        if (slot.isHighlightable()) {
            int colour = getSlotColor(slot.index), inside = ArfKit.SLOT - 1;
            g.fillGradient(RenderType.guiOverlay(), slot.x, slot.y, slot.x + inside, slot.y + inside, colour, colour, 0);
        }
    }

    /** Where the panel leaves room for the tutorial's tracker beside its inventory, or null. */
    @Nullable
    public Rect2i freeCorner() {
        return null;
    }
}
