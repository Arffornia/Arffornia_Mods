package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.screen.diagram.DiagramState;
import fr.thegostsniperfr.arffornia.client.screen.diagram.Diagrams;
import fr.thegostsniperfr.arffornia.client.screen.diagram.MachineDiagram;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineScreenLayout;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * The screen every machine shares, in the vanilla look (decision 2026-12-16, direction C "Schéma vanilla"): the grey
 * panel, inputs on the left, the machine drawn in the middle by its {@link MachineDiagram} and animated from the craft,
 * outputs on the right, the player's inventory below. Tabs on the left edge (JEI's item list owns the right) give the
 * status, the power and, when JEI knows the machine, its recipes.
 */
public class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    /** Below the FTB Library sidebar at 320x240 (72x32 GUI px in the top left corner). */
    public static final int TAB_Y = 24;
    public static final int TAB_W = 24;
    public static final int TAB_H = 28;
    private static final ResourceLocation TAB = ResourceLocation.withDefaultNamespace("advancements/tab_left_middle");
    private static final ResourceLocation TAB_TOP = ResourceLocation.withDefaultNamespace("advancements/tab_left_top");
    private static final ResourceLocation TAB_HOVER = ResourceLocation.withDefaultNamespace("advancements/tab_left_middle_selected");
    private static final ResourceLocation TAB_TOP_HOVER = ResourceLocation.withDefaultNamespace("advancements/tab_left_top_selected");
    private static final ResourceLocation CHECKMARK = ResourceLocation.withDefaultNamespace("icon/checkmark");

    private enum Tab {
        STATUS, POWER, RECIPES
    }

    private final MachineDiagram diagram;
    private final List<Tab> tabs = new ArrayList<>();
    private float ticks;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.diagram = Diagrams.of(menu.machineId());
        this.imageWidth = MachineScreenLayout.WIDTH;
        this.imageHeight = MachineScreenLayout.HEIGHT;
        this.titleLabelY = 6;
        this.inventoryLabelX = MachineScreenLayout.INVENTORY_X;
        this.inventoryLabelY = MachineScreenLayout.INVENTORY_LABEL_Y;
    }

    @Override
    protected void init() {
        super.init();
        topPos = ArfKit.clearOfSidebar(leftPos, topPos, imageHeight, height);
        tabs.clear();
        tabs.add(Tab.STATUS);
        tabs.add(Tab.POWER);
        if (RecipeViewer.get().has(menu.machineId())) {
            tabs.add(Tab.RECIPES);
        }
    }

    /** The tabs' boxes in screen coordinates, for JEI to keep its overlays clear of them. */
    public List<int[]> tabAreas() {
        List<int[]> areas = new ArrayList<>();
        for (int i = 0; i < tabs.size(); i++) {
            areas.add(new int[] {leftPos - TAB_W, topPos + TAB_Y + i * TAB_H, TAB_W, TAB_H});
        }
        return areas;
    }

    @Override
    public void containerTick() {
        super.containerTick();
        ticks++;
    }

    DiagramState state(float partialTick) {
        int filled = 0;
        for (int i = 0; i < menu.layout().inputs(); i++) {
            if (menu.getSlot(i).hasItem()) {
                filled |= 1 << i;
            }
        }
        var data = menu.data();
        return new DiagramState(MachineData.status(data), data.get(MachineData.PROGRESS) / (float) MachineData.PROGRESS_SCALE,
                data.get(MachineData.BURN) / (float) MachineData.PROGRESS_SCALE, data.get(MachineData.DRIVE), menu.hasFuel(), menu.hasTank(),
                BuiltInRegistries.FLUID.byId(data.get(MachineData.FLUID_ID)), data.get(MachineData.FLUID_AMOUNT),
                data.get(MachineData.FLUID_CAPACITY), MachineData.energy(data), MachineData.capacity(data), data.get(MachineData.TIME),
                ticks + partialTick, menu.screenLayout(), filled);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty() && hoveredSlot == null) {
            List<Component> lines = tooltip(state(partialTick), mouseX, mouseY);
            if (!lines.isEmpty()) {
                graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            }
        }
    }

    private List<Component> tooltip(DiagramState state, int mouseX, int mouseY) {
        int tab = hoveredTab(mouseX, mouseY);
        if (tab >= 0) {
            return tabTooltip(tabs.get(tab), state);
        }
        return diagram.tooltip(state, mouseX - leftPos, mouseY - topPos);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        Slot slot = hoveredSlot;
        if (menu.getCarried().isEmpty() && slot != null && !slot.hasItem() && menu.hasFuel()
                && slot.x == menu.screenLayout().fuel().x() && slot.y == menu.screenLayout().fuel().y()) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.fuel"), x, y);
            return;
        }
        super.renderTooltip(graphics, x, y);
    }

    private int hoveredTab(double mouseX, double mouseY) {
        for (int i = 0; i < tabs.size(); i++) {
            int x = leftPos - TAB_W;
            int y = topPos + TAB_Y + i * TAB_H;
            if (mouseX >= x && mouseX < x + TAB_W && mouseY >= y && mouseY < y + TAB_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int tab = hoveredTab(mouseX, mouseY);
        if (button == 0 && tab >= 0 && tabs.get(tab) == Tab.RECIPES) {
            RecipeViewer.get().show(menu.machineId());
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        return hoveredTab(mouseX, mouseY) < 0 && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, button);
    }

    private List<Component> tabTooltip(Tab tab, DiagramState state) {
        List<Component> lines = new ArrayList<>();
        switch (tab) {
            case STATUS -> {
                MachineStatus status = state.status();
                lines.add(Component.translatable(status.translationKey()).withStyle(status == MachineStatus.RUNNING ? ChatFormatting.DARK_GREEN
                        : blocked(status) ? ChatFormatting.RED : ChatFormatting.GRAY));
                if (state.running() && state.craftTicks() > 0) {
                    lines.add(Component.translatable("gui.arffornia.machine.progress", Math.round(state.progress() * 100), state.secondsLeft())
                            .withStyle(ChatFormatting.GRAY));
                }
                lines.add(Component.translatable("gui.arffornia.machine.hint." + status.name().toLowerCase(java.util.Locale.ROOT))
                        .withStyle(ChatFormatting.GRAY));
            }
            case POWER -> {
                lines.add(Component.translatable("gui.arffornia.machine.tab.power"));
                if (state.onRotation()) {
                    lines.add(Component.translatable("gui.arffornia.machine.drive.rotation").withStyle(ChatFormatting.GRAY));
                }
                if (state.hasFuel()) {
                    lines.add(Component.translatable("gui.arffornia.machine.drive.fire", Math.round(state.burn() * 100)).withStyle(ChatFormatting.GRAY));
                    lines.add(Component.translatable("gui.arffornia.machine.fuel").withStyle(ChatFormatting.GRAY));
                }
                if (state.energyCapacity() > 0 && (!state.hasFuel() || state.energy() > 0)) {
                    lines.add(Component.translatable("gui.arffornia.machine.energy", state.energy(), state.energyCapacity())
                            .withStyle(ChatFormatting.GRAY));
                }
            }
            case RECIPES -> {
                lines.add(Component.translatable("gui.arffornia.machine.tab.recipes"));
                lines.add(Component.translatable("gui.arffornia.machine.tab.recipes_hint").withStyle(ChatFormatting.GRAY));
            }
        }
        return lines;
    }

    /** States the player must act on: the status tab shows a red mark. */
    private static boolean blocked(MachineStatus status) {
        return switch (status) {
            case NO_ENERGY, OUTPUT_FULL, LOCKED, NOT_FORMED, TOO_SMALL, NO_FLUID_PORT, STOPPED -> true;
            default -> false;
        };
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        DiagramState state = state(partialTick);
        int hovered = hoveredTab(mouseX, mouseY);
        for (int i = 0; i < tabs.size(); i++) {
            int x = leftPos - 28;
            int y = topPos + TAB_Y + i * TAB_H;
            ResourceLocation sprite = i == 0 ? (hovered == i ? TAB_TOP_HOVER : TAB_TOP) : (hovered == i ? TAB_HOVER : TAB);
            graphics.blitSprite(sprite, x, y, 32, TAB_H);
            GuiLint.target("tab", leftPos - TAB_W, y, TAB_W, TAB_H, "");
        }
        VanillaGui.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            VanillaGui.slot(graphics, leftPos + slot.x, topPos + slot.y);
        }
        for (int i = 0; i < tabs.size(); i++) {
            drawTabIcon(graphics, tabs.get(i), state, leftPos - 21, topPos + TAB_Y + i * TAB_H + 6);
        }
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos, topPos, 0);
        diagram.draw(graphics, font, state);
        graphics.pose().popPose();
    }

    private void drawTabIcon(GuiGraphics graphics, Tab tab, DiagramState state, int x, int y) {
        switch (tab) {
            case STATUS -> {
                MachineStatus status = state.status();
                if (status == MachineStatus.RUNNING) {
                    graphics.blitSprite(CHECKMARK, x + 4, y + 4, 9, 8);
                } else if (blocked(status)) {
                    VanillaGui.badge(graphics, font, x + 3, y + 3);
                } else {
                    graphics.renderItem(new ItemStack(Items.CLOCK), x, y);
                }
            }
            case POWER -> graphics.renderItem(new ItemStack(state.onRotation() ? BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("create",
                    "shaft")).orElse(Items.GRINDSTONE) : state.hasFuel() ? Items.COAL : Items.REDSTONE), x, y);
            case RECIPES -> graphics.renderItem(new ItemStack(Items.BOOK), x, y);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        DiagramState state = state(0);
        int right = imageWidth - 8;
        Component progress = state.running() && state.craftTicks() > 0
                ? Component.translatable("gui.arffornia.machine.progress", Math.round(state.progress() * 100), state.secondsLeft())
                : null;
        int titleWidth = font.width(title);
        if (progress != null && titleLabelX + titleWidth + 8 + font.width(progress) <= right) {
            graphics.drawString(font, progress, right - font.width(progress), titleLabelY, VanillaGui.LABEL, false);
        }
        graphics.drawString(font, title, titleLabelX, titleLabelY, VanillaGui.LABEL, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, VanillaGui.LABEL, false);
        diagram.labels(graphics, font, state);
    }
}
