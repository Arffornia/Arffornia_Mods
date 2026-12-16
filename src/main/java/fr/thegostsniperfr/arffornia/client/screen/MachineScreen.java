package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.MachineKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.screen.diagram.DiagramLines;
import fr.thegostsniperfr.arffornia.client.screen.diagram.DiagramState;
import fr.thegostsniperfr.arffornia.client.screen.diagram.Diagrams;
import fr.thegostsniperfr.arffornia.client.screen.diagram.MachineDiagram;
import fr.thegostsniperfr.arffornia.client.screen.diagram.StepState;
import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineScreenLayout;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.multiblock.MachinePorts;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.network.ServerboundTogglePortPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.ARROW_X;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.ARROW_Y;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.BIG_SLOT_X;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.BIG_SLOT_Y;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.GAUGE_H;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.GAUGE_W;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.GAUGE_X;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.GAUGE_Y;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.WINDOW_H;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.WINDOW_W;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.WINDOW_X;
import static fr.thegostsniperfr.arffornia.machine.MachineScreenLayout.WINDOW_Y;

/**
 * The screen every machine shares (owner pick 2026-12-16, docs design/game-screens.md: direction A with B's title
 * plaque and glass gauge, C's ready stamp). The vanilla grey panel; the machine's name on a plaque of its family's
 * material and, beside it, the progress or what to do in one short sentence; inputs and the fire on the left; the
 * machine drawn in the process window with numbered steps and the stepper rail; the arrow filling to the real progress
 * into the 26 px result slot, the second output centred under it, the tank's glass gauge under the arrow. Tabs on the
 * left edge (JEI's item list owns the right) open one flyout at a time: status, the Ports panel (each port block of the
 * structure switched on or off, {@link ServerboundTogglePortPacket}) and the recipes in JEI.
 */
public class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    /** Below the FTB Library sidebar at 320x240 (72x32 GUI px in the top left corner). */
    public static final int TAB_Y = 24;
    public static final int TAB_W = 24;
    public static final int TAB_H = 28;
    private static final int PLAQUE_X = 6;
    private static final int PLAQUE_Y = 3;
    private static final int FLYOUT_W = 128;
    private static final int FLYOUT_PAD = 7;
    private static final int CLOSE = 11;
    /** Space between a Ports row's text and its checkbox. */
    private static final int PORT_TEXT_GAP = 8;
    /** The fluid drop over the tank gauge, direction B. */
    private static final int DROP_X = GAUGE_X + (GAUGE_W - MachineKit.DROP_W) / 2;
    private static final int DROP_Y = GAUGE_Y - MachineKit.DROP_H;
    /** Height of the energy column's label above it. */
    private static final int ENERGY_LABEL_H = 10;
    /** One line of the header's second row, over the top of the process window. */
    private static final int ASK_ROW_H = 11;
    private static final ResourceLocation TAB = ResourceLocation.withDefaultNamespace("advancements/tab_left_middle");
    private static final ResourceLocation TAB_TOP = ResourceLocation.withDefaultNamespace("advancements/tab_left_top");
    private static final ResourceLocation TAB_HOVER = ResourceLocation.withDefaultNamespace("advancements/tab_left_middle_selected");
    private static final ResourceLocation TAB_TOP_HOVER = ResourceLocation.withDefaultNamespace("advancements/tab_left_top_selected");
    private static final ResourceLocation CHECKMARK = ResourceLocation.withDefaultNamespace("icon/checkmark");

    enum Tab {
        STATUS, PORTS, RECIPES
    }

    private final MachineDiagram diagram;
    private final List<Tab> tabs = new ArrayList<>();
    @Nullable
    private Tab open;
    private RecipeHints hints = RecipeHints.NONE;
    private float ticks;
    private int homeLeft;
    private int portScroll;
    /** The open flyout takes the panel's place: the screen is too narrow for it beside the panel. */
    private boolean covering;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.diagram = Diagrams.of(menu.machineId());
        this.imageWidth = MachineScreenLayout.WIDTH;
        this.imageHeight = MachineScreenLayout.HEIGHT;
        this.inventoryLabelX = MachineScreenLayout.INVENTORY_X;
        this.inventoryLabelY = MachineScreenLayout.INVENTORY_LABEL_Y;
    }

    @Override
    protected void init() {
        super.init();
        topPos = ArfKit.clearOfSidebar(leftPos, topPos, imageHeight, height);
        homeLeft = leftPos;
        tabs.clear();
        tabs.add(Tab.STATUS);
        if (!menu.ports().isEmpty()) {
            tabs.add(Tab.PORTS);
        }
        if (RecipeViewer.get().has(menu.machineId())) {
            tabs.add(Tab.RECIPES);
        }
        refreshHints();
        place();
    }

    /** Opens a tab's flyout, as a click on the tab does; for the screenshot runs. */
    public void openTab(String name) {
        setOpen(Tab.valueOf(name.toUpperCase(Locale.ROOT)));
    }

    /** Turns the mouse wheel over the open flyout, one notch per row; for the screenshot runs. */
    public void scrollFlyout(int rows) {
        int[] box = flyoutBox();
        for (int notch = 0; notch < rows; notch++) {
            mouseScrolled(box[0] + box[2] / 2.0, box[1] + box[3] / 2.0, 0, -1);
        }
    }

    private void setOpen(@Nullable Tab tab) {
        open = tab;
        place();
    }

    /**
     * Where the open flyout goes, as vanilla's recipe book: left of the tabs; else the panel slides right to make room;
     * else (a screen under about 350 GUI px wide) the flyout takes the panel's place and the slots wait under it.
     */
    private void place() {
        leftPos = homeLeft;
        covering = false;
        if (open == null) {
            return;
        }
        int need = 2 + flyoutWidth() + 26;
        if (homeLeft >= need) {
            return;
        }
        if (need + imageWidth + 2 <= width) {
            leftPos = need;
        } else {
            covering = true;
        }
    }

    /** True while a flyout hides the slots: nothing under it can be clicked. */
    public boolean hidesSlots() {
        return covering;
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return !covering && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    /** The tabs' and the open flyout's boxes in screen coordinates, for JEI to keep its overlays clear of them. */
    public List<int[]> tabAreas() {
        List<int[]> areas = new ArrayList<>();
        for (int i = 0; i < tabs.size(); i++) {
            areas.add(new int[] {leftPos - TAB_W, tabY(i), TAB_W, TAB_H});
        }
        int[] flyout = flyoutBox();
        if (flyout != null) {
            areas.add(flyout);
        }
        return areas;
    }

    private int tabY(int i) {
        return topPos + TAB_Y + i * TAB_H;
    }

    @Override
    public void containerTick() {
        super.containerTick();
        ticks++;
        refreshHints();
    }

    private void refreshHints() {
        List<ItemStack> inputs = new ArrayList<>();
        for (int i = 0; i < menu.layout().inputs(); i++) {
            inputs.add(menu.getSlot(i).getItem());
        }
        hints = RecipeHints.of(menu.machineId(), inputs);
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

    private Slot output(int i) {
        return menu.getSlot(menu.layout().inputs() + i);
    }

    private boolean showsEnergy(DiagramState s) {
        return !s.hasFuel() && !s.onRotation() && s.energyCapacity() > 0;
    }

    /** States the player must act on: the status tab shows a red badge. */
    private static boolean blocked(MachineStatus status) {
        return switch (status) {
            case NO_ENERGY, OUTPUT_FULL, LOCKED, NOT_FORMED, TOO_SMALL, NO_FLUID_PORT, STOPPED -> true;
            default -> false;
        };
    }

    /** What to do now, in one short sentence for the title row; null when nothing is asked. */
    @Nullable
    private Component ask(DiagramState s) {
        return switch (s.status()) {
            case OUTPUT_FULL -> Component.translatable("gui.arffornia.machine.note.output_full_fix");
            case NO_ENERGY -> s.onRotation() ? Component.translatable("gui.arffornia.machine.note.too_slow_fix", KineticDrive.MIN_RPM)
                    : Component.translatable(s.hasFuel() ? "gui.arffornia.machine.note.fire_out_fix" : "gui.arffornia.machine.note.no_power_fix");
            case NO_FLUID_PORT -> Component.translatable("gui.arffornia.machine.note.no_tank_fix");
            case LOCKED, NOT_FORMED, TOO_SMALL, STOPPED -> Component.translatable(s.status().translationKey());
            case IDLE -> hints.missing().isEmpty() ? null
                    : Component.translatable("gui.arffornia.machine.missing", hints.missing().getFirst().getHoverName());
            default -> null;
        };
    }

    private boolean ready(DiagramState s) {
        return s.status() == MachineStatus.IDLE && output(0).hasItem();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        DiagramState state = state(partialTick);
        if (covering) {
            renderTransparentBackground(graphics);
            drawTabs(graphics, state, mouseX, mouseY);
            renderFlyout(graphics, state, mouseX, mouseY);
            int tab = hoveredTab(mouseX, mouseY);
            if (tab >= 0) {
                graphics.renderTooltip(font, tabName(tabs.get(tab)), mouseX, mouseY);
            }
            renderPortTooltip(graphics, mouseX, mouseY);
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300);
        renderFlyout(graphics, state, mouseX, mouseY);
        graphics.pose().popPose();
        if (insideFlyout(mouseX, mouseY)) {
            renderPortTooltip(graphics, mouseX, mouseY);
            return;
        }
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty() && hoveredSlot == null) {
            List<Component> lines = tooltip(state, mouseX, mouseY);
            if (!lines.isEmpty()) {
                graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            }
        }
    }

    private List<Component> tooltip(DiagramState s, int mouseX, int mouseY) {
        int tab = hoveredTab(mouseX, mouseY);
        if (tab >= 0) {
            return List.of(tabName(tabs.get(tab)));
        }
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        int tankTop = s.hasTank() ? DROP_Y : GAUGE_Y;
        if (MachineDiagram.inside(x, y, GAUGE_X - 1, tankTop, GAUGE_W + 2, GAUGE_Y + GAUGE_H - tankTop) && (s.hasTank() || s.status() == MachineStatus.NO_FLUID_PORT)) {
            return s.hasTank() ? List.of(DiagramLines.tank(s), Component.translatable("gui.arffornia.machine.tank_port").withStyle(ChatFormatting.GRAY))
                    : List.of(Component.translatable("gui.arffornia.machine.note.no_tank").withStyle(ChatFormatting.RED),
                    Component.translatable("gui.arffornia.machine.note.no_tank_fix").withStyle(ChatFormatting.GRAY));
        }
        if (showsEnergy(s) && MachineDiagram.inside(x, y, energyBox()[0], energyBox()[1], energyBox()[2], energyBox()[3])) {
            return List.of(Component.translatable("gui.arffornia.machine.energy", s.energy(), s.energyCapacity()));
        }
        if (MachineDiagram.inside(x, y, ARROW_X, ARROW_Y, VanillaGui.ARROW_W, VanillaGui.ARROW_H) && s.running() && s.craftTicks() > 0) {
            return List.of(Component.translatable("gui.arffornia.machine.progress", Math.round(s.progress() * 100), s.secondsLeft()));
        }
        int dx = x - WINDOW_X - 1;
        int dy = y - WINDOW_Y - 1;
        if (MachineDiagram.inside(dx, dy, 0, 0, MachineDiagram.W, MachineDiagram.H)) {
            return diagram.tooltip(s, dx, dy);
        }
        if (MachineDiagram.inside(dx, dy, 0, MachineDiagram.H, MachineDiagram.W, MachineKit.STEPPER_H)) {
            return stepLines(s);
        }
        return List.of();
    }

    private List<Component> stepLines(DiagramState s) {
        List<Component> lines = new ArrayList<>();
        List<StepState> steps = diagram.steps(s);
        for (int i = 0; i < steps.size(); i++) {
            ChatFormatting style = switch (steps.get(i)) {
                case ACTIVE -> ChatFormatting.WHITE;
                case DONE -> ChatFormatting.GREEN;
                case BLOCKED -> ChatFormatting.RED;
                case IDLE -> ChatFormatting.GRAY;
            };
            lines.add(Component.translatable("gui.arffornia.machine.step", i + 1, Component.translatable(diagram.stepKeys(s).get(i))).withStyle(style));
        }
        return lines;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        Slot slot = hoveredSlot;
        if (menu.getCarried().isEmpty() && slot != null && !slot.hasItem()) {
            int index = menu.slots.indexOf(slot);
            if (menu.hasFuel() && index == menu.layout().size()) {
                graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.fuel"), x, y);
                return;
            }
            ItemStack ghost = ghostFor(index);
            if (!ghost.isEmpty()) {
                String key = index < menu.layout().inputs() ? "gui.arffornia.machine.ghost.input" : "gui.arffornia.machine.ghost.output";
                graphics.renderTooltip(font, Component.translatable(key, ghost.getHoverName()), x, y);
                return;
            }
            if (index == menu.layout().inputs() + 1) {
                graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.second_output"), x, y);
                return;
            }
        }
        super.renderTooltip(graphics, x, y);
    }

    /** The ghost item for menu slot {@code index}: a missing ingredient in an empty input, the expected result in an empty output. */
    private ItemStack ghostFor(int index) {
        int inputs = menu.layout().inputs();
        if (index < inputs) {
            int empty = 0;
            for (int i = 0; i < index; i++) {
                if (!menu.getSlot(i).hasItem()) {
                    empty++;
                }
            }
            return !menu.getSlot(index).hasItem() && empty < hints.missing().size() ? hints.missing().get(empty) : ItemStack.EMPTY;
        }
        if (index < menu.layout().size() && !menu.getSlot(index).hasItem()) {
            return hints.result(index - inputs);
        }
        return ItemStack.EMPTY;
    }

    private int hoveredTab(double mouseX, double mouseY) {
        for (int i = 0; i < tabs.size(); i++) {
            int x = leftPos - TAB_W;
            int y = tabY(i);
            if (mouseX >= x && mouseX < x + TAB_W && mouseY >= y && mouseY < y + TAB_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int[] box = flyoutBox();
        if (box != null && button == 0 && inside(mouseX, mouseY, box[0] + box[2] - CLOSE - 4, box[1] + 4, CLOSE, CLOSE)) {
            setOpen(null);
            return true;
        }
        if (box != null && open == Tab.PORTS && button == 0) {
            for (int row = 0; row < visiblePorts(); row++) {
                int i = portScroll + row;
                int[] check = portCheckbox(box, row);
                if (inside(mouseX, mouseY, check[0], check[1], check[2], check[3])) {
                    PacketDistributor.sendToServer(new ServerboundTogglePortPacket(menu.containerId, i, menu.portState(i) != MachinePorts.State.ON));
                    return true;
                }
            }
        }
        if (insideFlyout(mouseX, mouseY) || covering && inside(mouseX, mouseY, leftPos, topPos, imageWidth, imageHeight)) {
            return true;
        }
        int tab = hoveredTab(mouseX, mouseY);
        if (button == 0 && tab >= 0) {
            Tab clicked = tabs.get(tab);
            if (clicked == Tab.RECIPES) {
                RecipeViewer.get().show(menu.machineId());
            } else {
                setOpen(open == clicked ? null : clicked);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private boolean insideFlyout(double mouseX, double mouseY) {
        int[] box = flyoutBox();
        return box != null && inside(mouseX, mouseY, box[0], box[1], box[2], box[3]);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        return hoveredTab(mouseX, mouseY) < 0 && !insideFlyout(mouseX, mouseY) && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, button);
    }

    private Component tabName(Tab tab) {
        return Component.translatable("gui.arffornia.machine.tab." + tab.name().toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ flyout

    private static final int PORT_ROW = 22;

    private static ItemLike portBlock(PortKind kind) {
        return switch (kind) {
            case ITEM_INPUT -> ModBlocks.ITEM_INPUT_PORT.get();
            case ITEM_OUTPUT -> ModBlocks.ITEM_OUTPUT_PORT.get();
            case ENERGY_INPUT -> ModBlocks.ENERGY_INPUT_PORT.get();
            case FLUID_INPUT -> ModBlocks.FLUID_INPUT_PORT.get();
            case FLUID_OUTPUT -> ModBlocks.FLUID_OUTPUT_PORT.get();
            case FIREBOX -> ModBlocks.FIREBOX.get();
        };
    }

    private static int portRole(PortKind kind) {
        return kind.carriesEnergy() ? MachineKit.ROLE_ENERGY : kind == PortKind.ITEM_OUTPUT || kind == PortKind.FLUID_OUTPUT
                ? MachineKit.ROLE_OUTPUT : MachineKit.ROLE_INPUT;
    }

    private Component portName(PortKind kind) {
        return Component.translatable("gui.arffornia.machine.port." + kind.getSerializedName());
    }

    private Component portSide(int index, MachinePorts.State state) {
        MachinePorts.Entry entry = menu.ports().get(index);
        Component side = Component.translatable("gui.arffornia.machine.port.side",
                Component.translatable("gui.arffornia.machine.face." + entry.face().getSerializedName()));
        return switch (state) {
            case ON -> side;
            case PARTIAL -> Component.translatable("gui.arffornia.machine.port.with_state", side, Component.translatable("gui.arffornia.machine.port.partial"));
            case OFF -> Component.translatable("gui.arffornia.machine.port.with_state", side, Component.translatable("gui.arffornia.machine.port.off"));
        };
    }

    private int flyoutWidth() {
        if (covering) {
            return imageWidth;
        }
        if (open != Tab.PORTS) {
            return FLYOUT_W;
        }
        int text = font.width(tabName(Tab.PORTS)) + 18 + CLOSE + 4;
        for (int i = 0; i < menu.ports().size(); i++) {
            // the widest state, not the current one: a toggle must not widen the flyout past where place() put it
            int side = 0;
            for (MachinePorts.State state : MachinePorts.State.values()) {
                side = Math.max(side, font.width(portSide(i, state)));
            }
            text = Math.max(text, Math.max(font.width(portName(menu.ports().get(i).kind())), side) + 24 + PORT_TEXT_GAP + CLOSE);
        }
        return Math.max(FLYOUT_W, text + 2 * FLYOUT_PAD);
    }

    private int flyoutHeight(DiagramState s) {
        return open == Tab.PORTS ? 24 + visiblePorts() * PORT_ROW + 4 : 24 + flyoutLines(s).size() * 10 + 4;
    }

    /** The checkbox of the flyout's row {@code row} (counted from the first row shown) in screen coordinates. */
    private int[] portCheckbox(int[] box, int row) {
        return new int[] {box[0] + box[2] - FLYOUT_PAD - CLOSE, box[1] + 24 + row * PORT_ROW + 5, CLOSE, CLOSE};
    }

    private List<FormattedCharSequence> flyoutLines(DiagramState s) {
        int width = flyoutWidth() - 2 * FLYOUT_PAD;
        List<FormattedCharSequence> lines = new ArrayList<>();
        MachineStatus status = s.status();
        int colour = status == MachineStatus.RUNNING ? VanillaGui.STEP_DONE : blocked(status) ? VanillaGui.RED : VanillaGui.LABEL;
        lines.addAll(font.split(Component.translatable(status.translationKey()).withColor(colour & 0xFFFFFF), width));
        if (s.running() && s.craftTicks() > 0) {
            lines.addAll(font.split(Component.translatable("gui.arffornia.machine.progress", Math.round(s.progress() * 100), s.secondsLeft()), width));
        }
        lines.addAll(font.split(Component.translatable("gui.arffornia.machine.hint." + status.name().toLowerCase(Locale.ROOT)), width));
        lines.add(FormattedCharSequence.EMPTY);
        lines.addAll(font.split(DiagramLines.drive(s), width));
        if (s.hasFuel() && !s.onRotation()) {
            lines.addAll(font.split(Component.translatable("gui.arffornia.machine.fuel"), width));
        }
        return lines;
    }

    /** The highest the flyout may start: below other mods' buttons in the screen's top-left corner (FTB's sidebar). */
    private int flyoutTop() {
        int top = 2;
        for (GuiEventListener child : children()) {
            if (child instanceof AbstractWidget widget && widget.visible && widget.getX() < leftPos - 26) {
                top = Math.max(top, widget.getBottom() + 2);
            }
        }
        return top;
    }

    /** The open flyout's box in screen coordinates, or null: left of the tabs, or in the panel's place on a narrow screen. */
    @Nullable
    private int[] flyoutBox() {
        if (open == null) {
            return null;
        }
        int w = flyoutWidth();
        int h = flyoutHeight(state(0));
        if (covering) {
            return new int[] {leftPos, topPos, w, Math.min(h, imageHeight)};
        }
        int x = leftPos - 26 - w;
        int y = tabY(tabs.indexOf(open)) - 4;
        y = Math.max(flyoutTop(), Math.min(y, height - h - 2));
        return new int[] {x, y, w, h};
    }

    private void renderFlyout(GuiGraphics g, DiagramState s, int mouseX, int mouseY) {
        int[] box = flyoutBox();
        if (box == null) {
            return;
        }
        int x = box[0];
        int y = box[1];
        VanillaGui.panel(g, x, y, box[2], box[3]);
        drawTabIcon(g, open, s, x + FLYOUT_PAD - 1, y + 5);
        g.drawString(font, tabName(open), x + FLYOUT_PAD + 18, y + 9, VanillaGui.LABEL, false);
        int cx = x + box[2] - CLOSE - 4;
        int cy = y + 4;
        boolean hover = inside(mouseX, mouseY, cx, cy, CLOSE, CLOSE);
        VanillaGui.inset(g, cx, cy, CLOSE, CLOSE, hover ? 0xFFDADADA : VanillaGui.PANEL);
        g.drawString(font, "x", cx + 3, cy + 1, VanillaGui.LABEL, false);
        GuiLint.target("button", cx, cy, CLOSE, CLOSE, "x");
        if (open == Tab.PORTS) {
            renderPorts(g, box, mouseX, mouseY);
            return;
        }
        List<FormattedCharSequence> lines = flyoutLines(s);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x + FLYOUT_PAD, y + 24 + i * 10, VanillaGui.LABEL, false);
        }
    }

    /** Over a partly switched-off port's row: what "partly off" means. */
    private void renderPortTooltip(GuiGraphics g, int mouseX, int mouseY) {
        int[] box = flyoutBox();
        if (box == null || open != Tab.PORTS) {
            return;
        }
        for (int row = 0; row < visiblePorts(); row++) {
            int i = portScroll + row;
            if (menu.portState(i) == MachinePorts.State.PARTIAL && inside(mouseX, mouseY, box[0], box[1] + 24 + row * PORT_ROW, box[2], PORT_ROW)) {
                g.renderTooltip(font, font.split(Component.translatable("gui.arffornia.machine.port.partial_hint"), 160), mouseX, mouseY);
            }
        }
    }

    /** One row per port: its block in a frame of its role colour, what it carries, its side and state, and an on/off box. */
    private void renderPorts(GuiGraphics g, int[] box, int mouseX, int mouseY) {
        int visible = visiblePorts();
        portScroll = Math.max(0, Math.min(portScroll, menu.ports().size() - visible));
        for (int row = 0; row < visible; row++) {
            int i = portScroll + row;
            MachinePorts.Entry entry = menu.ports().get(i);
            MachinePorts.State state = menu.portState(i);
            int rx = box[0] + FLYOUT_PAD;
            int ry = box[1] + 24 + row * PORT_ROW;
            g.fill(rx, ry, rx + 20, ry + 20, portRole(entry.kind()));
            g.fill(rx + 1, ry + 1, rx + 19, ry + 19, 0xFF1E1E1E);
            g.renderItem(new ItemStack(portBlock(entry.kind())), rx + 2, ry + 2);
            if (state == MachinePorts.State.OFF) {
                g.fill(RenderType.guiOverlay(), rx + 2, ry + 2, rx + 18, ry + 18, 0x998B8B8B);
            }
            g.drawString(font, portName(entry.kind()), rx + 24, ry + 1, state == MachinePorts.State.OFF ? VanillaGui.STEP_IDLE : VanillaGui.LABEL, false);
            g.drawString(font, portSide(i, state), rx + 24, ry + 11, VanillaGui.STEP_IDLE, false);
            int[] check = portCheckbox(box, row);
            boolean hover = inside(mouseX, mouseY, check[0], check[1], check[2], check[3]);
            VanillaGui.inset(g, check[0], check[1], check[2], check[3], hover ? 0xFFA0A0A0 : VanillaGui.SLOT_FILL);
            if (state == MachinePorts.State.ON) {
                g.blitSprite(CHECKMARK, check[0] + 1, check[1] + 2, 9, 8);
            } else if (state == MachinePorts.State.PARTIAL) {
                g.fill(check[0] + 3, check[1] + 5, check[0] + 8, check[1] + 7, VanillaGui.WHITE);
            }
            GuiLint.target("checkbox", check[0], check[1], check[2], check[3], "");
        }
        if (visible < menu.ports().size()) {
            int trackX = box[0] + box[2] - 4;
            int trackY = box[1] + 24;
            int trackH = visible * PORT_ROW - 2;
            int thumbH = Math.max(6, trackH * visible / menu.ports().size());
            int thumbY = trackY + (trackH - thumbH) * portScroll / (menu.ports().size() - visible);
            g.fill(trackX, trackY, trackX + 2, trackY + trackH, VanillaGui.SLOT_FILL);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, VanillaGui.SLOT_DARK);
        }
    }

    /** How many port rows the flyout shows at once: a 4-kiln Alloy Furnace has more ports than a 1080p screen at scale 4 has rows. */
    private int visiblePorts() {
        int room = (covering ? imageHeight : height - flyoutTop() - 2) - 28;
        return Math.min(menu.ports().size(), Math.max(1, room / PORT_ROW));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (open == Tab.PORTS && insideFlyout(mouseX, mouseY)) {
            portScroll = Math.max(0, Math.min(portScroll - (int) Math.signum(scrollY), menu.ports().size() - visiblePorts()));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ------------------------------------------------------------------ background

    /** The FE column, under its label where the flame stands on a fuel machine. */
    private int[] energyBox() {
        int top = menu.screenLayout().flame().y() + ENERGY_LABEL_H;
        return new int[] {menu.screenLayout().fuel().x() + 1, top, 14, WINDOW_Y + WINDOW_H - top};
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        DiagramState state = state(partialTick);
        drawTabs(graphics, state, mouseX, mouseY);
        drawSlots(graphics, state);
        drawRightColumn(graphics, state);
        drawWindow(graphics, state);
    }

    /** The tabs, then the panel they stand behind (or the flyout that takes its place). */
    private void drawTabs(GuiGraphics graphics, DiagramState state, int mouseX, int mouseY) {
        int hovered = hoveredTab(mouseX, mouseY);
        for (int i = 0; i < tabs.size(); i++) {
            boolean lit = hovered == i || open == tabs.get(i);
            ResourceLocation sprite = i == 0 ? (lit ? TAB_TOP_HOVER : TAB_TOP) : (lit ? TAB_HOVER : TAB);
            graphics.blitSprite(sprite, leftPos - 28, tabY(i), 32, TAB_H);
            GuiLint.target("tab", leftPos - TAB_W, tabY(i), TAB_W, TAB_H, "");
        }
        if (!covering) {
            VanillaGui.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        }
        for (int i = 0; i < tabs.size(); i++) {
            drawTabIcon(graphics, tabs.get(i), state, leftPos - 21, tabY(i) + 6);
        }
    }

    private void drawSlots(GuiGraphics g, DiagramState s) {
        int inputs = menu.layout().inputs();
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (i == inputs) {
                MachineKit.bigSlot(g, leftPos + BIG_SLOT_X, topPos + BIG_SLOT_Y);
            } else {
                VanillaGui.slot(g, leftPos + slot.x, topPos + slot.y);
            }
            if (i < menu.layout().size()) {
                ItemStack ghost = ghostFor(i);
                if (!ghost.isEmpty()) {
                    MachineKit.ghostItem(g, ghost, leftPos + slot.x, topPos + slot.y);
                }
            }
        }
        if (menu.layout().outputs() > 1) {
            Slot second = output(1);
            MachineKit.roleOutline(g, leftPos + second.x - 1, topPos + second.y - 1, 18, 18, MachineKit.ROLE_OUTPUT);
            int leaderX = leftPos + Math.max(second.x + 7, BIG_SLOT_X + 3);
            g.fill(leaderX, topPos + BIG_SLOT_Y + 27, leaderX + 2, topPos + second.y - 3, MachineKit.ROLE_OUTPUT);
        }
        if (s.hasFuel()) {
            MachineScreenLayout.Pos flame = menu.screenLayout().flame();
            VanillaGui.flame(g, leftPos + flame.x(), topPos + flame.y(), s.running() ? s.burn() : 0F);
        } else if (showsEnergy(s)) {
            int[] box = energyBox();
            MachineKit.energyGauge(g, leftPos + box[0], topPos + box[1], box[2], box[3], s.energy() / (float) s.energyCapacity());
        }
    }

    private void drawRightColumn(GuiGraphics g, DiagramState s) {
        VanillaGui.arrow(g, leftPos + ARROW_X, topPos + ARROW_Y, s.running() ? s.progress() : 0F);
        int pipeY = topPos + WINDOW_Y + 1 + 86;
        if (s.hasTank()) {
            VanillaGui.pipe(g, 3, leftPos + WINDOW_X + WINDOW_W, pipeY, leftPos + GAUGE_X - 1, pipeY);
            MachineKit.fluidDrop(g, leftPos + DROP_X, topPos + DROP_Y, s.fluid(), s.fluidAmount() <= 0);
            MachineKit.glassGauge(g, diagram.family(), leftPos + GAUGE_X, topPos + GAUGE_Y, GAUGE_W, GAUGE_H, s.fluid(), s.fluidAmount(),
                    s.fluidCapacity());
        } else if (s.status() == MachineStatus.NO_FLUID_PORT) {
            MachineKit.missingGauge(g, leftPos + GAUGE_X, topPos + GAUGE_Y, GAUGE_W, GAUGE_H);
        }
    }

    private void drawWindow(GuiGraphics g, DiagramState s) {
        int wx = leftPos + WINDOW_X;
        int wy = topPos + WINDOW_Y;
        MachineKit.processWindow(g, diagram.family(), wx, wy, WINDOW_W, WINDOW_H);
        List<StepState> steps = diagram.steps(s);
        g.enableScissor(wx + 1, wy + 1, wx + 1 + MachineDiagram.W, wy + 1 + MachineDiagram.H);
        g.pose().pushPose();
        g.pose().translate(wx + 1, wy + 1, 0);
        diagram.draw(g, font, s);
        diagram.chips(g, font, s, steps);
        if (ready(s) && askRow(s).isEmpty()) {
            MachineKit.readyStamp(g, font, MachineDiagram.W - 3 - MachineKit.readyStampWidth(font), 3);
        }
        g.pose().popPose();
        g.disableScissor();
        List<Component> names = diagram.stepKeys(s).stream().map(key -> (Component) Component.translatable(key)).toList();
        MachineKit.stepper(g, font, wx + 4, wy + 1 + MachineDiagram.H + 2, MachineDiagram.W - 6, names, steps, diagram.current(s));
    }

    private void drawTabIcon(GuiGraphics graphics, Tab tab, DiagramState state, int x, int y) {
        switch (tab) {
            case STATUS -> {
                MachineStatus status = state.status();
                if (status == MachineStatus.RUNNING || ready(state)) {
                    graphics.blitSprite(CHECKMARK, x + 4, y + 4, 9, 8);
                } else if (blocked(status)) {
                    VanillaGui.badge(graphics, font, x + 3, y + 3);
                } else {
                    graphics.renderItem(new ItemStack(Items.CLOCK), x, y);
                }
            }
            case PORTS -> graphics.renderItem(new ItemStack(Items.HOPPER), x, y);
            case RECIPES -> graphics.renderItem(new ItemStack(Items.BOOK), x, y);
        }
    }

    // ------------------------------------------------------------------ labels, over the items

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        DiagramState state = state(0);
        MachineKit.plaque(graphics, font, diagram.family(), PLAQUE_X, PLAQUE_Y, title);
        int colour = urgent(state) ? VanillaGui.RED : VanillaGui.LABEL;
        Component right = headerLine(state);
        if (right != null) {
            graphics.drawString(font, right, imageWidth - 7 - font.width(right), PLAQUE_Y + 4, colour, false);
        }
        List<FormattedCharSequence> ask = askRow(state);
        if (!ask.isEmpty()) {
            // the header's second row: the same grey and ink, right-aligned under it, over the top of the window
            int h = ask.size() * ASK_ROW_H;
            graphics.fill(WINDOW_X, WINDOW_Y, WINDOW_X + WINDOW_W, WINDOW_Y + h, VanillaGui.PANEL);
            graphics.fill(WINDOW_X, WINDOW_Y + h, WINDOW_X + WINDOW_W, WINDOW_Y + h + 1, VanillaGui.SLOT_DARK);
            GuiLint.box(graphics, "well", WINDOW_X, WINDOW_Y, imageWidth - 7 - WINDOW_X, h, colour, VanillaGui.PANEL, "", false);
            for (int i = 0; i < ask.size(); i++) {
                graphics.drawString(font, ask.get(i), imageWidth - 7 - font.width(ask.get(i)), WINDOW_Y + 2 + i * ASK_ROW_H, colour, false);
            }
        }
        if (showsEnergy(state)) {
            int[] box = energyBox();
            MachineKit.gaugeLabel(graphics, font, Component.translatable("gui.arffornia.machine.energy_label"), box[0], box[1] - ENERGY_LABEL_H + 1, box[2]);
        }
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, VanillaGui.LABEL, false);
        drawBlocked(graphics, state);
    }

    /**
     * The words beside the plaque: the progress while it runs (shortened to fit beside a long name: "30 % · 6 s", then
     * the percentage alone), else what to do now when it fits there; null when nothing goes on the title row.
     */
    @Nullable
    private Component headerLine(DiagramState s) {
        if (s.running() && s.craftTicks() > 0) {
            int percent = Math.round(s.progress() * 100);
            for (Component line : List.of(Component.translatable("gui.arffornia.machine.progress", percent, s.secondsLeft()),
                    Component.translatable("gui.arffornia.machine.progress_short", percent, s.secondsLeft()))) {
                if (fitsHeader(line)) {
                    return line;
                }
            }
            return Component.translatable("gui.arffornia.machine.percent", percent);
        }
        Component ask = s.running() ? null : ask(s);
        return ask != null && fitsHeader(ask) ? ask : null;
    }

    private boolean urgent(DiagramState s) {
        return !s.running() && s.status() != MachineStatus.IDLE || !hints.missing().isEmpty() && s.status() == MachineStatus.IDLE;
    }

    private boolean fitsHeader(Component text) {
        return PLAQUE_X + MachineKit.plaqueWidth(font, title) + 6 + font.width(text) <= imageWidth - 7;
    }

    /**
     * What to do now when it is too long for the title row beside a long name (French mostly): the header's second row,
     * one line right-aligned under the first, across the window and the result column; empty when the title row holds it
     * or nothing is asked.
     */
    private List<FormattedCharSequence> askRow(DiagramState s) {
        Component ask = s.running() ? null : ask(s);
        if (ask == null || fitsHeader(ask)) {
            return List.of();
        }
        List<FormattedCharSequence> lines = font.split(ask, imageWidth - 7 - WINDOW_X);
        // the shipped asks fit one line in both languages; a long item name wraps rather than losing its end
        return lines.size() > 2 ? lines.subList(0, 2) : lines;
    }

    /** The one place the player must act on, framed red with a badge: the outputs, the fuel or power, the missing tank. */
    private void drawBlocked(GuiGraphics g, DiagramState s) {
        switch (s.status()) {
            case OUTPUT_FULL -> {
                // each output framed on its own: one frame around both would cut through the slots and the tank between them
                VanillaGui.blocked(g, BIG_SLOT_X, BIG_SLOT_Y, MachineKit.BIG_SLOT, MachineKit.BIG_SLOT);
                for (int i = 1; i < menu.layout().outputs(); i++) {
                    Slot slot = output(i);
                    VanillaGui.blocked(g, slot.x - 2, slot.y - 2, 20, 20);
                }
                VanillaGui.badge(g, font, BIG_SLOT_X + MachineKit.BIG_SLOT - 5, BIG_SLOT_Y - 6);
            }
            case NO_ENERGY -> {
                if (s.hasFuel()) {
                    MachineScreenLayout.Pos fuel = menu.screenLayout().fuel();
                    VanillaGui.blocked(g, fuel.x() - 1, fuel.y() - 1, 18, 18);
                    VanillaGui.badge(g, font, fuel.x() + 12, fuel.y() - 6);
                } else if (showsEnergy(s)) {
                    int[] box = energyBox();
                    VanillaGui.blocked(g, box[0], box[1], box[2], box[3]);
                    // on the empty column's top, clear of its "FE" label
                    VanillaGui.badge(g, font, box[0] + (box[2] - 9) / 2, box[1] + 2);
                }
            }
            case NO_FLUID_PORT -> {
                VanillaGui.blocked(g, GAUGE_X, GAUGE_Y, GAUGE_W, GAUGE_H);
                VanillaGui.badge(g, font, GAUGE_X + GAUGE_W - 5, GAUGE_Y - 6);
            }
            default -> {
            }
        }
    }
}
