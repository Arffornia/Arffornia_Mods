package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.MachineFamily;
import fr.thegostsniperfr.arffornia.client.gui.MachineKit;
import fr.thegostsniperfr.arffornia.machine.MachineScreenLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The hero of a machine screen: the machine drawn in the process window, animated from the craft's progress, its
 * numbered steps on the drawing and on the stepper rail under it. Coordinates are relative to the window's drawing
 * area, {@link #W} by {@link #H}; the screen clips to it.
 */
public interface MachineDiagram {
    int W = MachineScreenLayout.WINDOW_W - 2;
    int H = MachineScreenLayout.WINDOW_H - 2 - MachineKit.STEPPER_H;

    MachineFamily family();

    /** Lang keys of the steps, in order. */
    List<String> stepKeys();

    /** Lang keys of the steps as the machine runs now: a step may be named after the drive feeding it. */
    default List<String> stepKeys(DiagramState state) {
        return stepKeys();
    }

    /** How each step is drawn now. */
    List<StepState> steps(DiagramState state);

    /** The step the stepper opens into a pill: the one running or stuck, or -1. */
    int current(DiagramState state);

    /** Draws the machine. */
    void draw(GuiGraphics g, Font font, DiagramState state);

    /** Draws the step chips with their leaders, after {@link #draw}. */
    void chips(GuiGraphics g, Font font, DiagramState state, List<StepState> steps);

    /** Tooltip lines for a hovered part of the drawing, or none. */
    default List<Component> tooltip(DiagramState state, int mouseX, int mouseY) {
        return List.of();
    }

    static boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }
}
