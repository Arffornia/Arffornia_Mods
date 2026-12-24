package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.jei.JeiLookup;
import fr.thegostsniperfr.arffornia.client.jei.RecipeCard;
import fr.thegostsniperfr.arffornia.client.multiblock.PartNames;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanIcons;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanView;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.multiblock.MachineWork;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/** The sheet of a machine: what it looks like, whole, block by block or taken apart, and what the player still needs to build it. */
public final class MachineSheetScreen extends FitScreen {
    static final int ROW_FILL = 0xFF1B131D;
    static final int ROW_LIT = 0xFF4A3A4F;
    static final int ENOUGH = ArfPlate.EDGE_DONE;
    static final int QUIET = 0xFFC9BBC7;
    private static final int MAX_W = 580;
    private static final int MAX_H = 330;
    private static final int WIDE = 500;
    private static final int TALL = 250;
    private static final int NATURAL_W = 427;
    private static final int NATURAL_H = 240;
    private static final int GAP = 6;
    private static final int HEAD = 27;
    private static final int TAB_H = 19;
    private static final int FOOT = 25;
    private static final int SHORT_FOOT = 21;
    private static final int RAIL_ROW = 27;
    /** With more machines than rows this high, the list scrolls. */
    private static final int LOWEST_RAIL_ROW = 18;
    private static final int RAIL_GAP = 2;
    private static final List<PlanView.Mode> VIEWS = List.of(PlanView.Mode.MACHINE, PlanView.Mode.APART);
    /** Under this height the text of two rows would touch. */
    private static final int LOWEST_ROW = 13;
    private static final int EXTRA_ROW = 23;
    private static final int VIEW_FILL = 0xFF17101A;
    private static final int VIEW_EDGE = 0xFF57465C;
    private static final int TIP_DEPTH = 400;
    private static final float TIP_H = 16;
    private static final float YAW = 32;
    private static final float PITCH = 24;
    private static final float DEGREES_RIGHT = 0.35F;
    private static final float DEGREES_UP = 0.3F;
    private static final float ZOOM_STEP = 1.12F;
    private static final float KEY_STEP = 20;
    private static final float CLICK_SLACK = 4;
    private static final Component CLOSE = Component.translatable("gui.arffornia.guide.close");

    enum Tab { BLOCKS, RECIPES, CONNECT }

    @Nullable
    private final Screen parent;
    private MachineSheet sheet;
    private PlanView view;
    private final PortLabels labels = new PortLabels();
    private PlanView.Mode mode = PlanView.Mode.MACHINE;
    private Tab tab = Tab.BLOCKS;
    private int layer;
    private int recipePage;
    /** The first machine of the list in sight. */
    private int railFrom;
    private List<RecipeCard> cards = List.of();
    private boolean hasTurned;
    /** The list tab shows what to gather to craft the blocks, instead of the blocks. */
    private boolean isRaw;
    @Nullable
    private SheetButton pinButton;
    @Nullable
    private SheetButton listLink;
    @Nullable
    private Block selected;
    @Nullable
    private Block hovered;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private boolean isWide;
    private List<Stock.Need> listed = List.of();
    private List<MultiblockDefinition> machines = List.of();
    private Component about = Component.empty();

    private MachineSheetScreen(MultiblockDefinition definition, @Nullable Screen parent) {
        super(definition.master().getName());
        this.parent = parent;
        show(definition);
    }

    /** Opens the sheet of {@code machine}, over {@code parent} which comes back when it closes. Returns whether the machine has one. */
    public static boolean open(String machine, @Nullable Screen parent) {
        return MachineSheet.definition(machine).map(definition -> {
            Stock.askWhatWasHad();
            Minecraft.getInstance().setScreen(new MachineSheetScreen(definition, parent));
            return true;
        }).orElse(false);
    }

    /** Opens the sheet in one of the states the GUI lint shoots, its camera already still. */
    public static void openForTests(String state) {
        String machine = state.contains("of_") ? state.substring(state.indexOf("of_") + 3) : state.endsWith("assembler") || state.equals("apart") ? "assembler" : "smelter";
        open(machine, null);
        if (Minecraft.getInstance().screen instanceof MachineSheetScreen screen) {
            if (machine.equals("assembler")) {
                screen.choose(state.startsWith("firebox") ? ModBlocks.FIREBOX.get() : ModBlocks.ENERGY_INPUT_PORT.get());
                screen.select(null);
            }
            switch (state) {
                case "line" -> LineScreen.open(screen);
                case "card_extra" -> screen.select(ModBlocks.FLUID_OUTPUT_PORT.get());
                case "layer" -> screen.showLayer(1);
                case "apart" -> screen.show(PlanView.Mode.APART);
                case "card" -> screen.select(ModBlocks.FIREBOX.get());
                case "card_assembler" -> screen.select(ModBlocks.ENERGY_INPUT_PORT.get());
                case "materials_assembler" -> screen.showRaw(true);
                case "recipes", "recipes_assembler" -> screen.showTab(Tab.RECIPES);
                case "connect", "connect_assembler", "firebox_assembler" -> screen.showTab(Tab.CONNECT);
                default -> screen.showTab(state.startsWith("connect_") ? Tab.CONNECT : Tab.BLOCKS);
            }
            screen.view.settle();
        }
    }

    private void show(MultiblockDefinition definition) {
        sheet = MachineSheet.of(definition);
        view = new PlanView(sheet.plan(), YAW, PITCH);
        layer = 0;
        recipePage = 0;
        cards = JeiLookup.cards(definition.id());
        tab = tab == Tab.RECIPES && cards.isEmpty() ? Tab.BLOCKS : tab;
        selected = null;
        applyView();
    }

    private void applyView() {
        // the finished machine hides the blocks it is made of
        view.show(mode == PlanView.Mode.MACHINE && tab == Tab.BLOCKS && selected != null ? PlanView.Mode.BLOCKS : mode);
        view.showLayers(layer == 0 ? sheet.plan().height() : layer);
    }

    // ------------------------------------------------------------------ what the player does

    void show(PlanView.Mode mode) {
        this.mode = mode;
        layer = 0;
        applyView();
        refresh();
    }

    void showLayer(int layer) {
        this.layer = layer;
        isRaw = false;
        selected = null;
        if (layer == 0) {
            mode = mode == PlanView.Mode.BLOCKS ? PlanView.Mode.MACHINE : mode;
        } else {
            mode = mode == PlanView.Mode.MACHINE ? PlanView.Mode.BLOCKS : mode;
        }
        tab = Tab.BLOCKS;
        applyView();
        refresh();
    }

    private void showTab(Tab shown) {
        tab = shown;
        selected = null;
        applyView();
        refresh();
    }

    private void showRaw(boolean isRaw) {
        this.isRaw = isRaw;
        layer = 0;
        mode = mode == PlanView.Mode.BLOCKS ? PlanView.Mode.MACHINE : mode;
        applyView();
        refresh();
        if (minecraft.getLastInputType().isKeyboard()) {
            setFocused(listLink);
        }
    }

    private PinnedList.Kind kind() {
        return isRaw ? PinnedList.Kind.MATERIALS : PinnedList.Kind.BLOCKS;
    }

    private Component pinName() {
        return Component.translatable(PinnedList.isPinned(sheet.plan().definition(), kind()) ? "gui.arffornia.guide.unpin" : "gui.arffornia.guide.pin");
    }

    private void togglePin() {
        PinnedList.toggle(sheet.plan().definition(), kind());
        pinButton.setMessage(pinName());
    }

    void choose(Block block) {
        sheet.choose(block);
        sheet = MachineSheet.of(sheet.plan().definition());
        view = view.of(sheet.plan());
        select(block);
    }

    void select(@Nullable Block block) {
        tab = block == null ? tab : Tab.BLOCKS;
        light(block);
    }

    /** Lights a port and turns the machine to show it, without leaving the tab; again to let it go. */
    void point(Block block) {
        light(block == selected ? null : block);
    }

    boolean isSelected(Block block) {
        return block == selected;
    }

    void showRecipes(int page) {
        recipePage = page;
        refresh();
    }

    private void light(@Nullable Block block) {
        selected = block;
        applyView();
        if (block != null) {
            List<MachineSheet.Port> ports = sheet.ports().stream().filter(port -> port.block().state().is(block)).toList();
            if (ports.size() == 1) {
                view.showFace(ports.getFirst().front());
            }
        }
        refresh();
    }

    private void refresh() {
        Component focus = getFocused() instanceof SheetButton button && minecraft.getLastInputType().isKeyboard() ? button.getMessage() : null;
        // the drag in progress goes on in the new control
        Class<?> held = getFocused() instanceof ViewArea || getFocused() instanceof LayerSlider ? getFocused().getClass() : null;
        rebuildWidgets();
        if (held != null) {
            children().stream().filter(held::isInstance).findFirst().ifPresent(this::setFocused);
        }
        if (focus != null) {
            children().stream().filter(child -> child instanceof SheetButton button && button.getMessage().equals(focus)).findFirst().ifPresent(this::setFocused);
        }
    }

    private List<Stock.Need> needs() {
        return isRaw ? Stock.materials(sheet, sheet.needs(0)) : Stock.blocks(sheet.needs(layer));
    }

    @Override
    public void tick() {
        super.tick();
        children().forEach(child -> {
            if (child instanceof RecipeTab.CardArea card) {
                card.tick();
            }
        });
        // new buttons would lose the drag in progress
        if (!isDragging() && (!needs().equals(listed) || !Stock.offered(sheet.plan().definition()).equals(machines))) {
            refresh();
        }
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected int naturalWidth() {
        return NATURAL_W;
    }

    @Override
    protected int naturalHeight() {
        return NATURAL_H;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(panelX, panelY, panelW, panelH);
    }

    private int viewX() {
        return panelX + rail() + GAP;
    }

    private int viewY() {
        return panelY + HEAD;
    }

    private int viewWidth() {
        return sideX() - GAP - viewX();
    }

    private int viewHeight() {
        return panelY + panelH - GAP - viewY();
    }

    private int rail() {
        return isWide ? 104 : 33;
    }

    int sideWidth() {
        return isWide ? 178 : 153;
    }

    int sideX() {
        return panelX + panelW - GAP - sideWidth();
    }

    int bodyY() {
        return panelY + HEAD + TAB_H + 5;
    }

    int bodyBottom() {
        return panelY + panelH - GAP - foot();
    }

    private int foot() {
        return isTall() ? FOOT : SHORT_FOOT;
    }

    boolean isTall() {
        return panelH > TALL;
    }

    int rowHeight() {
        return isTall() ? 20 : 17;
    }

    MachineSheet sheet() {
        return sheet;
    }

    <T extends SheetButton> void add(T button) {
        addRenderableWidget(button);
    }

    void addCard(RecipeTab.CardArea card) {
        addRenderableWidget(card);
    }

    void draw(Renderable drawn) {
        addRenderableOnly(drawn);
    }

    @Override
    protected void init() {
        fitInit();
        panelW = Math.min(width - 12, MAX_W);
        panelH = Math.min(height - 10, MAX_H);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        isWide = panelW >= WIDE;
        hovered = null;
        listed = needs();
        machines = Stock.offered(sheet.plan().definition());
        about = about();
        addRail();
        add(pushed(panelX + panelW - GAP - closeWidth(), panelY + 5, closeWidth(), 18, CLOSE, false, this::onClose));
        // drawn under its buttons, but asked after them where a click goes
        ViewArea area = new ViewArea();
        addRenderableOnly(area);
        addViewButtons();
        addWidget(area);
        addTabs();
        addBody();
        addFoot();
    }

    /** What the tab leads to: the list goes with the player, the recipes to all that is made from their products. */
    private void addFoot() {
        int y = panelY + panelH - GAP - foot() + 1;
        pinButton = null;
        if (tab == Tab.BLOCKS) {
            pinButton = new SheetButton(sideX(), y, sideWidth(), foot() - 1, pinName(), (g, button, isLit) -> ArfPlate.button(g, button.getX(), button.getY(), button.getWidth(),
                    button.getHeight(), button.getMessage(), PinnedList.isPinned(sheet.plan().definition(), kind()), isLit), this::togglePin);
            add(pinButton);
        } else if (tab == Tab.RECIPES) {
            add(pushed(sideX(), y, sideWidth(), foot() - 1, Component.translatable("gui.arffornia.guide.unlocks"), false,
                    () -> JeiLookup.uses(JeiLookup.products(sheet.plan().definition().id()))));
        } else if (LineScreen.uses(sheet.plan().definition().trigger())) {
            add(pushed(sideX(), y, sideWidth(), foot() - 1, Component.translatable("gui.arffornia.guide.line.open"), false, () -> LineScreen.open(this)));
        }
    }

    private static int closeWidth() {
        return ArfPlate.buttonWidth(CLOSE);
    }

    private void addRail() {
        int room = panelH - 12;
        int rows = Math.min(machines.size(), (room + RAIL_GAP) / (LOWEST_RAIL_ROW + RAIL_GAP));
        int height = Math.min(RAIL_ROW, (room + RAIL_GAP) / rows - RAIL_GAP);
        railFrom = Math.clamp(railFrom, 0, machines.size() - rows);
        int y = panelY + 6;
        for (MultiblockDefinition definition : machines.subList(railFrom, railFrom + rows)) {
            Component name = definition.master().getName();
            boolean isCurrent = definition.id().equals(sheet.plan().definition().id());
            SheetButton button = new SheetButton(panelX + 5, y, rail() - 8, height, name, (g, self, isLit) -> railFace(g, self, definition, isCurrent, isLit), () -> {
                show(definition);
                refresh();
            });
            if (!isWide) {
                button.tip(name, SheetButton.TipSide.RIGHT);
            }
            add(button);
            y += height + RAIL_GAP;
        }
    }

    @Override
    protected boolean fitScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= panelX && mouseX < panelX + rail()) {
            int before = railFrom;
            railFrom = Math.max(0, railFrom - (int) Math.signum(scrollY));
            refresh();
            return railFrom != before;
        }
        return super.fitScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void railFace(GuiGraphics g, SheetButton button, MultiblockDefinition definition, boolean isCurrent, boolean isLit) {
        int x = button.getX(), y = button.getY(), height = button.getHeight();
        if (isCurrent) {
            ArfPlate.box(g, x, y, button.getWidth(), height, 0xFF8F7D94, ROW_LIT);
        } else if (isLit) {
            g.fill(x, y, x + button.getWidth(), y + height, 0xFF2B2030);
        }
        float icon = PlanIcons.machineSize(definition, Math.min(23, height - 2));
        PlanIcons.machine(g, definition, ArfKit.pixel(x + 1.5F + (23 - icon) / 2), ArfKit.pixel(y + (height - icon) / 2F), icon);
        if (isWide) {
            var lines = ArfKit.wrap(button.getMessage(), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, button.getWidth() - 30, height / 10);
            TutorialPaint.lines(g, lines, ArfKit.CAPTION, 10, x + 28, y + (height - 10 * lines.size()) / 2F, isCurrent ? ArfPlate.TITLE : QUIET, TutorialPaint.Align.LEFT);
        }
    }

    private void addViewButtons() {
        int x = viewX() + 5;
        for (PlanView.Mode shown : VIEWS) {
            Component name = Component.translatable("gui.arffornia.guide.view." + shown.name().toLowerCase(java.util.Locale.ROOT));
            int width = ArfPlate.buttonWidth(name);
            add(pushed(x, viewY() + viewHeight() - 24, width, 20, name, mode == shown, () -> show(shown)));
            x += width + 2;
        }
        addRenderableWidget(new LayerSlider(viewX() + viewWidth() - 4 - LayerSlider.WIDTH, viewY() + viewHeight() - 5 - LayerSlider.HEIGHT, sheet.plan().height(), layer, this::showLayer));
    }

    private static SheetButton pushed(int x, int y, int width, int height, Component name, boolean isPressed, Runnable action) {
        return new SheetButton(x, y, width, height, name,
                (g, button, isLit) -> ArfPlate.button(g, button.getX(), button.getY(), button.getWidth(), button.getHeight(), name, isPressed, isLit), action);
    }

    private void addTabs() {
        List<Tab> tabs = Stream.of(Tab.values()).filter(shown -> shown != Tab.RECIPES || !cards.isEmpty()).toList();
        List<Component> names = tabs.stream().<Component>map(shown -> Component.translatable("gui.arffornia.guide.tab." + shown.name().toLowerCase(java.util.Locale.ROOT))).toList();
        int natural = names.stream().mapToInt(ArfPlate::buttonWidth).sum() + 2 * (names.size() - 1);
        int x = sideX();
        for (int i = 0; i < names.size(); i++) {
            Tab shown = tabs.get(i);
            int width = i == names.size() - 1 ? sideX() + sideWidth() - x : ArfPlate.buttonWidth(names.get(i)) + (sideWidth() - natural) / names.size();
            add(pushed(x, panelY + HEAD, width, TAB_H, names.get(i), tab == shown, () -> showTab(shown)));
            x += width + 2;
        }
    }

    private void addBody() {
        if (tab == Tab.BLOCKS && selected != null) {
            BlockCard.add(this, selected);
            return;
        }
        switch (tab) {
            case BLOCKS -> addList();
            case RECIPES -> RecipeTab.add(this, cards, recipePage);
            case CONNECT -> ConnectTab.add(this);
        }
    }

    /** A quiet text button, underlined. */
    static SheetButton link(int x, int y, Component text, Runnable action) {
        int width = (int) Math.ceil(ArfKit.width(text, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION));
        return new SheetButton(x, y, width, 14, text, (g, button, isLit) -> {
            int colour = isLit ? 0xFFFFFFFF : ArfPlate.TEXT;
            ArfKit.centredText(g, text, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, button.getX(), button.getY(), 13, colour, TutorialPaint.Align.LEFT);
            g.fill(button.getX(), button.getY() + 12, button.getX() + width, button.getY() + 13, isLit ? colour : ArfPlate.KEY_EDGE);
        }, action);
    }

    static SheetButton slot(int x, int y, int size, ItemStack stack, int count, boolean isPressed, Runnable action) {
        return new SheetButton(x, y, size, size, stack.getHoverName(), (g, button, isLit) -> {
            ArfPlate.slot(g, button.getX(), button.getY(), size, isLit || isPressed);
            TutorialPaint.item(g, stack, button.getX() + size / 2F, button.getY() + size / 2F, PlanIcons.itemSize(size * 0.8F));
            if (count > 1) {
                ArfPlate.count(g, count, button.getX() + size - 1, button.getY() + size - 1);
            }
        }, action).tip(stack.getHoverName(), SheetButton.TipSide.ABOVE);
    }

    /** A cell of a grid whose neighbours share its border: it answers clicks up to that line, not on it. */
    static SheetButton gridCell(int x, int y, int size, ItemStack stack, Runnable action) {
        return new SheetButton(x, y, size - 1, size - 1, stack.getHoverName(), (g, button, isLit) -> {
            ArfPlate.gridCell(g, button.getX(), button.getY(), size, isLit);
            TutorialPaint.item(g, stack, button.getX() + size / 2F, button.getY() + size / 2F, PlanIcons.itemSize(size * 0.8F));
        }, action).tip(stack.getHoverName(), SheetButton.TipSide.ABOVE);
    }

    // ------------------------------------------------------------------ the list of blocks

    private void addList() {
        int lacking = listed.stream().mapToInt(Stock.Need::lacking).sum();
        Component title = isRaw ? Component.translatable(listed.isEmpty() ? "gui.arffornia.guide.materials.none" : "gui.arffornia.guide.materials.title")
                : layer > 0 ? Component.translatable("gui.arffornia.guide.layer_of", layer, sheet.plan().height())
                : lacking == 0 ? Component.translatable("gui.arffornia.guide.have_all")
                : lacking == 1 ? Component.translatable("gui.arffornia.plan.lacking_one") : Component.translatable("gui.arffornia.plan.lacking", lacking);
        int titleColour = lacking == 0 ? ENOUGH : ArfPlate.LACKING;
        int top = bodyY();
        listLink = link(0, top, Component.translatable(isRaw ? "gui.arffornia.guide.back" : "gui.arffornia.guide.materials"), () -> showRaw(!isRaw));
        listLink.setX(sideX() + sideWidth() - listLink.getWidth());
        add(listLink);
        int titleWidth = sideWidth() - listLink.getWidth() - 6;
        draw((g, mouseX, mouseY, partialTick) -> TutorialPaint.lines(g, titleLines(title, titleWidth), ArfKit.CAPTION, 11, sideX(), top + 2, titleColour,
                TutorialPaint.Align.LEFT));
        int y = top + 4 + 11 * titleLines(title, titleWidth).size();
        List<Block> extras = isRaw || layer > 0 ? List.of() : sheet.extras();
        int height = Math.max(LOWEST_ROW, Math.min(rowHeight(), (bodyBottom() - y - extras.size() * EXTRA_ROW) / Math.max(1, listed.size())));
        for (Stock.Need need : listed) {
            addNeed(need, y, height);
            y += height;
        }
        for (Block extra : extras) {
            addExtra(extra, y);
            y += EXTRA_ROW;
        }
    }

    /** A block the machine does without: its name and, in the place of a count, what it is for. */
    private void addExtra(Block block, int y) {
        Component use = ConnectTab.optional(sheet, block);
        add(new SheetButton(sideX(), y, sideWidth(), EXTRA_ROW, PartNames.of(block), (g, self, isLit) -> {
            g.fill(self.getX(), y, self.getX() + self.getWidth(), y + EXTRA_ROW, isLit ? ROW_LIT : ROW_FILL);
            float icon = PlanIcons.itemSize(15);
            TutorialPaint.item(g, new ItemStack(block), self.getX() + 2 + icon / 2, y + EXTRA_ROW / 2F, icon);
            float left = self.getX() + 6 + icon;
            ArfKit.text(g, self.getMessage(), ArfKit.Font.TEXT, ArfKit.CAPTION, left, y + 2, ArfPlate.TEXT, TutorialPaint.Align.LEFT);
            ArfKit.text(g, use, ArfKit.Font.TEXT, ArfKit.CAPTION, left, y + 12, QUIET, TutorialPaint.Align.LEFT);
        }, () -> select(block)));
    }

    /** Wrapped again at each draw: the lines carry the font of the scale they are wrapped at, and the sheet may be drawn at a smaller one. */
    private static List<FormattedText> titleLines(Component title, int width) {
        return ArfKit.wrap(title, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, width, 2);
    }

    private void addNeed(Stock.Need need, int y, int height) {
        ItemStack stack = new ItemStack(need.item());
        Block block = isRaw ? null : Block.byItem(need.item());
        Component count = Component.translatable("gui.arffornia.guide.held_of", need.held(), need.wanted());
        SheetButton button = new SheetButton(sideX(), y, sideWidth(), height, block == null ? need.item().getDescription() : PartNames.of(block), (g, self, isLit) -> {
            int right = self.getX() + self.getWidth() - 3;
            float chestWidth = need.needsChests() ? PlanIcons.itemSize(10) + 3 : 0;
            row(g, self, stack, isLit || block != null && block == selected, right - ArfKit.width(count, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION) - chestWidth - 4);
            ArfKit.centredText(g, count, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, right, self.getY(), height, need.lacking() == 0 ? ENOUGH : ArfPlate.LACKING, TutorialPaint.Align.RIGHT);
            if (need.needsChests()) {
                float chest = PlanIcons.itemSize(10);
                TutorialPaint.item(g, new ItemStack(Items.CHEST), ArfKit.pixel(right - ArfKit.width(count, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION) - 3 - chest) + chest / 2,
                        self.getY() + height / 2F, chest);
            }
        }, block == null ? () -> JeiLookup.recipe(stack) : () -> select(block));
        if (block != null) {
            button.lights(block);
        }
        if (need.needsChests()) {
            button.tip(Component.translatable("gui.arffornia.guide.stock", need.carried(), need.inChests()), SheetButton.TipSide.LEFT);
        }
        add(button);
    }

    static void row(GuiGraphics g, SheetButton button, ItemStack stack, boolean isLit, float nameEnd) {
        int x = button.getX(), y = button.getY(), h = button.getHeight();
        g.fill(x, y, x + button.getWidth(), y + h, isLit ? ROW_LIT : ROW_FILL);
        g.fill(x, y + h - 1, x + button.getWidth(), y + h, 0xFF2A1F2D);
        float icon = PlanIcons.itemSize(15, h);
        TutorialPaint.item(g, stack, x + 2 + icon / 2, y + h / 2F, icon);
        ArfKit.centredText(g, ArfKit.fit(button.getMessage(), ArfKit.Font.TEXT, ArfKit.CAPTION, nameEnd - x - 6 - icon), ArfKit.Font.TEXT, ArfKit.CAPTION, x + 6 + icon, y, h, ArfPlate.TEXT, TutorialPaint.Align.LEFT);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ArfPlate.plate(g, panelX, panelY, panelW, panelH, 6, ArfPlate.EDGE);
        ArfKit.chamfer(g, panelX + 1, panelY + 1, rail() - 1, panelH - 2, 5.6F, 0, 0, 0, 0xFF150F18);
        float x = viewX() + ArfKit.text(g, title(), ArfKit.Font.DISPLAY, ArfKit.DISPLAY, viewX(), panelY + 7, ArfPlate.TITLE, TutorialPaint.Align.LEFT) + 7;
        ArfKit.centredText(g, ArfKit.fit(about, ArfKit.Font.TEXT, ArfKit.CAPTION, panelX + panelW - GAP - closeWidth() - 8 - x), ArfKit.Font.TEXT, ArfKit.CAPTION, x, panelY + 5, 18, QUIET, TutorialPaint.Align.LEFT);
    }

    /** What the machine is for, or that it is of no use yet: a player must read it before they gather the blocks. */
    private Component about() {
        MultiblockDefinition machine = sheet.plan().definition();
        String key = "gui.arffornia.guide.about." + (MachineWork.hasWork(minecraft.level.getRecipeManager(), machine) ? machine.id().getPath() : "no_recipe");
        return Language.getInstance().has(key) ? Component.translatable(key) : Component.empty();
    }

    Component title() {
        return sheet.plan().definition().master().getName();
    }

    @Override
    public Component getNarrationMessage() {
        return title();
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        SheetButton lit = children().stream().filter(child -> child instanceof SheetButton button && button.isHovered()).map(SheetButton.class::cast).findFirst()
                .orElse(minecraft.getLastInputType() != InputType.MOUSE && getFocused() instanceof SheetButton button ? button : null);
        children().stream().filter(child -> child instanceof RecipeTab.CardArea card && card.isHovered()).map(RecipeTab.CardArea.class::cast).findFirst()
                .ifPresent(card -> card.renderOver(g, mouseX, mouseY));
        if (lit != null) {
            hovered = lit.block();
            if (lit.tip() != null) {
                tip(g, lit, lit.tip());
            }
        } else if (mouseX >= viewX() && mouseX < viewX() + viewWidth() && !isDragging()) {
            labels.hiddenAt(mouseX - viewX(), mouseY - viewY()).ifPresent(top ->
                    tip(g, Component.translatable("gui.arffornia.guide.behind"), text -> viewX() + top.x - text / 2, viewY() + top.y - TIP_H - 2));
        }
    }

    private void tip(GuiGraphics g, SheetButton of, Component text) {
        tip(g, text, w -> switch (of.tipSide()) {
            case ABOVE -> of.getX() + (of.getWidth() - w) / 2;
            case LEFT -> of.getX() - w - 3;
            case RIGHT -> of.getX() + of.getWidth() + 3F;
        }, of.tipSide() == SheetButton.TipSide.ABOVE ? of.getY() - TIP_H - 2 : of.getY() + (of.getHeight() - TIP_H) / 2);
    }

    /** @param left where the tip starts, from its width */
    private void tip(GuiGraphics g, Component text, UnaryOperator<Float> left, float top) {
        float w = ArfKit.width(text, ArfKit.Font.TEXT, ArfKit.CAPTION) + 8;
        float h = TIP_H;
        float x = ArfKit.pixel(Math.max(2, Math.min(width - w - 2, left.apply(w))));
        float y = ArfKit.pixel(Math.max(2, top));
        g.pose().pushPose();
        g.pose().translate(0, 0, TIP_DEPTH);
        ArfPlate.box(g, x, y, w, h, 0xFF8F7D94, 0xFF0D080E);
        ArfKit.centredText(g, text, ArfKit.Font.TEXT, ArfKit.CAPTION, x + 4, y, h, ArfPlate.TEXT, TutorialPaint.Align.LEFT);
        g.pose().popPose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key >= GLFW.GLFW_KEY_1 && key < GLFW.GLFW_KEY_1 + VIEWS.size()) {
            show(VIEWS.get(key - GLFW.GLFW_KEY_1));
            return true;
        }
        double mouseX = minecraft.mouseHandler.xpos() * minecraft.getWindow().getGuiScaledWidth() / minecraft.getWindow().getScreenWidth() / fitScale();
        double mouseY = minecraft.mouseHandler.ypos() * minecraft.getWindow().getGuiScaledHeight() / minecraft.getWindow().getScreenHeight() / fitScale();
        if (children().stream().anyMatch(child -> child instanceof RecipeTab.CardArea card && card.key(key, scan, mouseX, mouseY))) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            showLayer(Math.floorMod(layer + (key == GLFW.GLFW_KEY_PAGE_UP ? 1 : -1), sheet.plan().height() + 1));
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && tab == Tab.BLOCKS && selected != null) {
            select(null);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    /** The 3D view: drag to turn, scroll to zoom, click a block to select it. */
    private final class ViewArea extends AbstractWidget implements GuiLint.Surface {
        private float dragged;

        private ViewArea() {
            super(viewX(), viewY(), viewWidth(), viewHeight(), Component.translatable("gui.arffornia.guide.turn"));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean isMachine = mode == PlanView.Mode.MACHINE && (tab != Tab.BLOCKS || selected == null);
            ArfPlate.box(g, getX(), getY(), width, height, VIEW_EDGE, VIEW_FILL);
            SheetButton over = children().stream().filter(child -> child instanceof SheetButton button && button.isMouseOver(mouseX, mouseY)).map(SheetButton.class::cast)
                    .findFirst().orElse(null);
            if (over != null) {
                hovered = over.block();
            } else if (isHovered()) {
                hovered = blockAt(mouseX, mouseY);
            } else if (minecraft.getLastInputType() == InputType.MOUSE) {
                hovered = null;
            }
            Block lit = hovered != null ? hovered : selected;
            view.highlight(lit);
            view.margins(PortLabels.side(sheet, width), 21);
            g.pose().pushPose();
            g.pose().translate(getX(), getY(), 0);
            view.draw(g, width, height, partialTick);
            if (view.isMoving()) {
                labels.clear();
            } else {
                labels.place(sheet, view, width, height, layer, isMachine, !hasTurned);
                labels.draw(g, lit);
            }
            g.pose().popPose();
            if (!hasTurned) {
                ArfKit.text(g, getMessage(), ArfKit.Font.TEXT, ArfKit.CAPTION, getX() + 9, getY() + 6, QUIET, TutorialPaint.Align.LEFT);
            }
        }

        @Nullable
        private Block blockAt(double mouseX, double mouseY) {
            double x = mouseX - getX(), y = mouseY - getY();
            return labels.at(x, y).or(() -> view.pick(x, y).map(block -> block.state().getBlock())).orElse(null);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            dragged = 0;
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            dragged += (float) (Math.abs(dragX) + Math.abs(dragY));
            hasTurned = true;
            view.turn((float) dragX * DEGREES_RIGHT, (float) dragY * DEGREES_UP);
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            Block clicked = blockAt(mouseX, mouseY);
            if (dragged < CLICK_SLACK && clicked != selected) {
                select(clicked);
            }
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            view.zoom(scrollY > 0 ? ZOOM_STEP : 1 / ZOOM_STEP);
            return true;
        }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            int right = key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_LEFT ? -1 : 0;
            int up = key == GLFW.GLFW_KEY_UP ? 1 : key == GLFW.GLFW_KEY_DOWN ? -1 : 0;
            if (right == 0 && up == 0) {
                return false;
            }
            hasTurned = true;
            view.turn(right * KEY_STEP * DEGREES_RIGHT, up * KEY_STEP * DEGREES_UP);
            return true;
        }

        @Override
        public void playDownSound(SoundManager sounds) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
