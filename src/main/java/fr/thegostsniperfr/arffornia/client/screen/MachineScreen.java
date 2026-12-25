package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.KitContainerScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.recipe.MachineNeeds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

/**
 * The screen every machine shares, drawn by the component kit so a new {@link fr.thegostsniperfr.arffornia.machine.SlotLayout}
 * needs no art: slots, an energy gauge, a progress bar and the machine status; for a firebox machine its fuel slot under
 * a flame, as in a furnace, and for a machine with a tank (spec 028) a fluid gauge on the right.
 */
public class MachineScreen extends KitContainerScreen<MachineMenu> {
    private static final int GAUGE_X = 10;
    private static final int GAUGE_Y = 17;
    private static final int GAUGE_WIDTH = 12;
    private static final int GAUGE_HEIGHT = 52;
    private static final int BAR_WIDTH = 24;
    private static final int BAR_HEIGHT = 8;
    private static final int TANK_X = 156;
    private static final int STATUS_RIGHT = 8;
    private static final int TOOLTIP_WIDTH = 200;
    private static final int FLAME_SIZE = 14;
    private static final int FLAME_X = MachineMenu.FUEL_X + 1;
    private static final int FLAME_Y = MachineMenu.FUEL_Y - FLAME_SIZE - 2;
    private static final int[] FLAME_HALF_WIDTHS = {1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 5, 4};

    private final MachineHints hints;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.hints = new MachineHints(menu);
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
        if (showsEnergy() && isHovering(GAUGE_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.energy",
                    MachineData.energy(menu.data()), MachineData.capacity(menu.data())), mouseX, mouseY);
        } else if (menu.hasTank() && isHovering(TANK_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            int amount = menu.data().get(MachineData.FLUID_AMOUNT);
            int capacity = menu.data().get(MachineData.FLUID_CAPACITY);
            Component tank = amount > 0 && fluid() != Fluids.EMPTY
                    ? Component.translatable("gui.arffornia.machine.tank", new FluidStack(fluid(), 1).getHoverName(), amount, capacity)
                    : Component.translatable("gui.arffornia.machine.tank_empty", capacity);
            if ((amount == 0 || lacksFluid()) && getsTar()) {
                renderTarTooltip(graphics, tank, mouseX, mouseY);
            } else {
                graphics.renderTooltip(font, tank, mouseX, mouseY);
            }
        } else if (lacksFluid() && getsTar() && isOverStatus(mouseX, mouseY)) {
            renderTarTooltip(graphics, MachineData.statusText(menu.data()), mouseX, mouseY);
        } else if (menu.hasFuel() && hoveredSlot == null
                && isHovering(MachineMenu.FUEL_X, FLAME_Y, 16, MachineMenu.FUEL_Y + 16 - FLAME_Y, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.fuel"), mouseX, mouseY);
        } else if (menu.hasFuel() && hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.x == MachineMenu.FUEL_X
                && hoveredSlot.y == MachineMenu.FUEL_Y) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.fuel"), mouseX, mouseY);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && menu.slots.indexOf(hoveredSlot) < menu.layout().inputs() && !hints.missing().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.add", MachineNeeds.names(hints.missing())), mouseX, mouseY);
        }
    }

    /** Also with a little in the tank, when a batch takes more. */
    private boolean lacksFluid() {
        return MachineData.status(menu.data()) == MachineStatus.NO_FLUID;
    }

    /** Every recipe of the Assembler that takes a fluid takes wood tar; the machine names any other fluid it waits for. */
    private boolean getsTar() {
        Fluid missing = BuiltInRegistries.FLUID.byId(menu.data().get(MachineData.MISSING_FLUID));
        return menu.machineId().equals(MachineTypes.ASSEMBLER.id()) && (missing == Fluids.EMPTY || missing == ModFluids.WOOD_TAR.get());
    }

    private void renderTarTooltip(GuiGraphics graphics, Component what, int mouseX, int mouseY) {
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(what, TOOLTIP_WIDTH));
        lines.addAll(font.split(Component.translatable("gui.arffornia.assembler.get_tar").withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        graphics.renderTooltip(font, lines, mouseX, mouseY);
    }

    private boolean isOverStatus(int mouseX, int mouseY) {
        int width = (int) Math.ceil(ArfKit.width(MachineData.statusText(menu.data()), ArfKit.Font.LABEL, ArfKit.CAPTION));
        return isHovering(imageWidth - STATUS_RIGHT - width, inventoryLabelY, width, font.lineHeight, mouseX, mouseY);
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
        hints.update();
        hints.drawMissing(graphics, leftPos, topPos);
        int capacity = MachineData.capacity(menu.data());
        float energy = capacity > 0 ? Math.min(MachineData.energy(menu.data()), capacity) / (float) capacity : 0;
        if (showsEnergy()) {
            ArfKit.gauge(graphics, leftPos + GAUGE_X, topPos + GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, energy, ArfTokens.ACCENT);
        }
        ArfKit.progress(graphics, leftPos + barX(), topPos + MachineMenu.SLOTS_Y + 4, barWidth(), BAR_HEIGHT,
                menu.data().get(MachineData.PROGRESS) / (float) MachineData.PROGRESS_SCALE);
        if (menu.hasFuel()) {
            int lit = (int) Math.ceil(FLAME_SIZE * Math.min(1F, menu.data().get(MachineData.BURN) / (float) MachineData.PROGRESS_SCALE));
            drawFlame(graphics, leftPos + FLAME_X, topPos + FLAME_Y, lit);
        }
        if (menu.hasTank()) {
            FluidGauge.render(graphics, leftPos + TANK_X, topPos + GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, fluid(),
                    menu.data().get(MachineData.FLUID_AMOUNT), menu.data().get(MachineData.FLUID_CAPACITY));
        }
    }

    /** A firebox machine with an empty buffer runs on fuel or rotation: an empty FE bar would only puzzle the player. */
    private boolean showsEnergy() {
        return !menu.hasFuel() || MachineData.energy(menu.data()) > 0;
    }

    /** A pixel flame, unlit rows in a dim ember tone and the burning part from the bottom up. */
    private static void drawFlame(GuiGraphics graphics, int x, int y, int lit) {
        for (int row = 0; row < FLAME_SIZE; row++) {
            int half = FLAME_HALF_WIDTHS[row];
            int left = x + FLAME_SIZE / 2 - half;
            boolean burning = row >= FLAME_SIZE - lit;
            int outer = burning ? ArfTokens.BRAND_ORANGE_STRONG : ArfTokens.PLUM_700;
            graphics.fill(left, y + row, left + 2 * half, y + row + 1, outer);
            if (burning && half > 2 && row > 3) {
                graphics.fill(left + 2, y + row, left + 2 * half - 2, y + row + 1, row > 9 ? ArfTokens.PLUM_50 : ArfTokens.TIER_5);
            }
        }
    }

    private Fluid fluid() {
        return BuiltInRegistries.FLUID.byId(menu.data().get(MachineData.FLUID_ID));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MachineStatus status = MachineData.status(menu.data());
        Component text = MachineData.statusText(menu.data());
        float statusWidth = ArfKit.width(text, ArfKit.Font.LABEL, ArfKit.CAPTION);
        ArfKit.containerTitle(graphics, title, titleLabelX, 5, imageWidth - 2 * titleLabelX);
        ArfKit.label(graphics, playerInventoryTitle, inventoryLabelX, inventoryLabelY, (int) (imageWidth - 2 * inventoryLabelX - statusWidth - 8));
        ArfKit.text(graphics, text, ArfKit.Font.LABEL, ArfKit.CAPTION, imageWidth - STATUS_RIGHT, inventoryLabelY,
                status == MachineStatus.RUNNING ? ArfTokens.SECOND_TEXT : ArfTokens.ACCENT_TEXT, TutorialPaint.Align.RIGHT);
    }
}
