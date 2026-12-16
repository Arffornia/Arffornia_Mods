package fr.thegostsniperfr.arffornia.client.screen.diagram;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The middle of a machine screen: the machine drawn step by step between its inputs (left) and outputs (right),
 * animated from the craft's progress. A state tied to a step (output full, no fuel or power, no fluid port) is framed
 * in red on that step with a short reason; other states stay in the status tab.
 */
public interface MachineDiagram {
    /** Draws the machine; coordinates relative to the panel's top left, after the slots. */
    void draw(GuiGraphics g, Font font, DiagramState state);

    /** Draws step labels, red frames and notes; same coordinates, after the items. */
    void labels(GuiGraphics g, Font font, DiagramState state);

    /** Tooltip lines for a hovered part of the drawing at panel coordinates, or none. */
    default List<Component> tooltip(DiagramState state, int mouseX, int mouseY) {
        return List.of();
    }

    static boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }
}
