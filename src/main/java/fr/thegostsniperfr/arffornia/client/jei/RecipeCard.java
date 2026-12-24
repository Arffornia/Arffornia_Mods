package fr.thegostsniperfr.arffornia.client.jei;

import net.minecraft.client.gui.GuiGraphics;

/** One recipe drawn by JEI itself inside a screen of ours; free of JEI's classes, which may be absent. */
public interface RecipeCard {
    int width();

    int height();

    void moveTo(int x, int y);

    void draw(GuiGraphics g, int mouseX, int mouseY);

    /** What lies over every card: the slot under the mouse and its tip. */
    void drawOver(GuiGraphics g, int mouseX, int mouseY);

    /** Moves on to the next item where a slot takes several. */
    void tick();

    /** As in JEI: a left click on an item shows how to make it, a right click what it is for. */
    boolean click(double mouseX, double mouseY, int button);

    /** JEI's own recipe and uses keys, on the item under the mouse. */
    boolean key(int key, int scan, double mouseX, double mouseY);
}
