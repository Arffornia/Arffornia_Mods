package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The screen every machine shares, drawn by the component kit so a new {@link fr.thegostsniperfr.arffornia.machine.SlotLayout}
 * needs no art: slots, an energy gauge, a progress bar and the machine status.
 */
public class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final int GAUGE_X = 10;
    private static final int GAUGE_Y = 17;
    private static final int GAUGE_WIDTH = 12;
    private static final int GAUGE_HEIGHT = 52;
    private static final int BAR_WIDTH = 24;
    private static final int BAR_HEIGHT = 8;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        topPos = ArfKit.clearOfSidebar(leftPos, topPos, imageHeight, height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(GAUGE_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.energy",
                    MachineData.energy(menu.data()), MachineData.capacity(menu.data())), mouseX, mouseY);
        }
    }

    private static int gap() {
        return MachineMenu.OUTPUT_X - MachineMenu.INPUT_X - MachineMenu.COLUMNS * 18;
    }

    private static int barWidth() {
        return Math.max(8, Math.min(BAR_WIDTH, gap() - 8));
    }

    private static int barX() {
        return MachineMenu.INPUT_X + MachineMenu.COLUMNS * 18 - 1 + (gap() - barWidth()) / 2;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ArfKit.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        ArfKit.slots(graphics, leftPos, topPos, menu.slots);
        int capacity = MachineData.capacity(menu.data());
        float energy = capacity > 0 ? Math.min(MachineData.energy(menu.data()), capacity) / (float) capacity : 0;
        ArfKit.gauge(graphics, leftPos + GAUGE_X, topPos + GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, energy, ArfTokens.ACCENT);
        ArfKit.progress(graphics, leftPos + barX(), topPos + MachineMenu.SLOTS_Y + 4, barWidth(), BAR_HEIGHT,
                menu.data().get(MachineData.PROGRESS) / (float) MachineData.PROGRESS_SCALE);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MachineStatus status = MachineData.status(menu.data());
        Component text = Component.translatable(status.translationKey());
        float statusWidth = ArfKit.width(text, ArfKit.Font.LABEL, ArfKit.CAPTION);
        ArfKit.containerTitle(graphics, title, titleLabelX, 5, imageWidth - 2 * titleLabelX);
        ArfKit.label(graphics, playerInventoryTitle, inventoryLabelX, inventoryLabelY, (int) (imageWidth - 2 * inventoryLabelX - statusWidth - 8));
        ArfKit.text(graphics, text, ArfKit.Font.LABEL, ArfKit.CAPTION, imageWidth - 8, inventoryLabelY,
                status == MachineStatus.RUNNING ? ArfTokens.SECOND_TEXT : ArfTokens.ACCENT_TEXT, TutorialPaint.Align.RIGHT);
    }
}
