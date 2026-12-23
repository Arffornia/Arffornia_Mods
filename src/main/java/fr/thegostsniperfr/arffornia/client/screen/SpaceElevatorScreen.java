package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.network.ServerboundDeliverModulePacket;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost;
import fr.thegostsniperfr.arffornia.client.web.ProgressionWebSession;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.network.ServerboundBuildElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Space Elevator: its storage on the left; on the right two tabs, the goal (the targeted milestone, what to
 * deliver with how much is inside, what it unlocks, Launch) and the build (the next phase, what it still needs, what
 * it opens, Build; once built, the Noyau module), then the player's inventory. Two kit panels sized to the 320x240 GUI canvas; the slots are where
 * {@link SpaceElevatorMenu} puts them. Without a target the goal tab proposes the milestones to target next. The build tab opens first while milestone deliveries are still closed.
 */
public class SpaceElevatorScreen extends AbstractContainerScreen<SpaceElevatorMenu> implements TutorialWidgetHost {
    private static final int STORAGE_W = 140;
    private static final int SIDE_W = 176;
    private static final int TAB_Y = 3;
    private static final int NAME_Y = 23;
    private static final int LABEL_Y = 38;
    private static final int BUTTON_Y = 88;
    private static final int NO_GOAL_TITLE_Y = 21;
    private static final int NEXT_ROW_Y = 36;
    private static final int NEXT_ROW_PITCH = 19;
    private static final int GRAPH_BUTTON_Y = 94;
    private static final int GRAPH_BUTTON_H = 16;
    private static final int BUILD_ROW_Y = 40;
    private static final int BUILD_ROW_H = 17;
    private static final int MODULE_ROWS = 4;
    private ArfButton launchButton;
    private ArfButton buildButton;
    private ArfButton deliverButton;
    private int laidOutStage;
    private boolean launchPacketSent = false;
    private final List<NextGoalButton> nextGoals = new ArrayList<>();
    private ArfButton graphButton;
    private ElevatorGoal laidOut;
    private boolean targetRefused;
    private boolean buildTab;
    private boolean tooltipShowsClosed;
    private int goalTabX;
    private int goalTabW;
    private int buildTabX;
    private int buildTabW;

    public SpaceElevatorScreen(SpaceElevatorMenu pMenu, Inventory pPlayerInventory, Component pTitle) {
        super(pMenu, pPlayerInventory, pTitle);
        this.imageWidth = SpaceElevatorMenu.SIDE_X + SIDE_W;
        this.imageHeight = 208;
        this.inventoryLabelX = SpaceElevatorMenu.SIDE_X + 8;
        this.inventoryLabelY = SpaceElevatorMenu.PLAYER_INVENTORY_Y - 12;
        this.buildTab = !pMenu.blockEntity.deliveriesOpen();
    }

    @Override
    protected void init() {
        super.init();
        this.topPos = ArfKit.clearOfSidebar(this.leftPos, this.topPos, this.imageHeight, this.height);
        this.laidOut = this.menu.goal();
        int buttonX = this.leftPos + SpaceElevatorMenu.UNLOCKS_X - 1;
        this.launchButton = this.addRenderableWidget(new ArfButton(buttonX, this.topPos + BUTTON_Y, 72, ArfKit.BUTTON_H,
                Component.translatable("gui.arffornia.space_elevator.launch"), ArfKit.Variant.PRIMARY, button -> {
                    PacketDistributor.sendToServer(new ServerboundLaunchElevatorPacket(this.menu.blockEntity.getBlockPos()));
                    this.launchPacketSent = true;
                }));
        this.buildButton = this.addRenderableWidget(new ArfButton(buttonX, this.topPos + BUTTON_Y, 72, ArfKit.BUTTON_H,
                Component.translatable("gui.arffornia.space_elevator.build"), ArfKit.Variant.PRIMARY,
                button -> PacketDistributor.sendToServer(new ServerboundBuildElevatorPacket(this.menu.blockEntity.getBlockPos()))));
        this.deliverButton = this.addRenderableWidget(new ArfButton(buttonX, this.topPos + BUTTON_Y, 72, ArfKit.BUTTON_H,
                Component.translatable("gui.arffornia.space_elevator.deliver"), ArfKit.Variant.PRIMARY,
                button -> PacketDistributor.sendToServer(new ServerboundDeliverModulePacket(this.menu.blockEntity.getBlockPos()))));
        this.deliverButton.setTooltip(Tooltip.create(Component.translatable("gui.arffornia.space_elevator.deliver_tooltip")));
        this.laidOutStage = moduleStage();
        this.nextGoals.clear();
        int rowX = this.leftPos + SpaceElevatorMenu.SIDE_X + 8;
        for (ElevatorGoal.Next next : this.laidOut.next()) {
            this.nextGoals.add(this.addRenderableWidget(new NextGoalButton(rowX,
                    this.topPos + NEXT_ROW_Y + this.nextGoals.size() * NEXT_ROW_PITCH, SIDE_W - 16, next, this::target)));
        }
        int graphY = this.nextGoals.isEmpty() ? GRAPH_BUTTON_Y : NEXT_ROW_Y + this.nextGoals.size() * NEXT_ROW_PITCH + 1;
        this.graphButton = this.addRenderableWidget(new ArfButton(rowX, this.topPos + graphY, SIDE_W - 16, GRAPH_BUTTON_H,
                Component.translatable("gui.arffornia.space_elevator.open_graph"), ArfKit.Variant.SECONDARY, button -> openGraph()));
        this.goalTabX = SpaceElevatorMenu.SIDE_X + 8;
        this.goalTabW = ArfKit.tabWidth(goalTabLabel());
        this.buildTabX = this.goalTabX + this.goalTabW;
        this.buildTabW = ArfKit.tabWidth(buildTabLabel());
        syncTab();
    }

    /** The graph is no container screen: left open behind it, the Elevator's menu would make the inventory ignore clicks. */
    private void openGraph() {
        this.minecraft.player.closeContainer();
        WebProgression.open();
    }

    private Component goalTabLabel() {
        return Component.translatable("gui.arffornia.space_elevator.tab.goal");
    }

    private Component buildTabLabel() {
        int phase = this.menu.blockEntity.phase();
        if (this.menu.module() != null) {
            return Component.translatable("gui.arffornia.space_elevator.tab.noyau");
        }
        return phase >= ElevatorPhases.LAST
                ? Component.translatable("gui.arffornia.space_elevator.tab.built")
                : Component.translatable("gui.arffornia.space_elevator.tab.build", phase, ElevatorPhases.LAST);
    }

    /** The stage whose module the build tab shows, or 0. */
    private int moduleStage() {
        return this.menu.module() == null ? 0 : this.menu.module().stage();
    }

    private boolean canDeliver() {
        return this.menu.module() != null && !this.menu.module().isDelivered();
    }

    private void syncTab() {
        this.deliverButton.visible = buildTab && canDeliver();
        this.menu.showingGoal = !buildTab;
        this.launchButton.visible = !buildTab && this.menu.details() != null;
        boolean choosing = !buildTab && this.laidOut.kind() == ElevatorGoal.Kind.CHOOSE;
        this.nextGoals.forEach(row -> row.visible = choosing);
        this.graphButton.visible = choosing;
        this.buildButton.visible = buildTab && this.menu.blockEntity.phase() < ElevatorPhases.LAST;
    }

    /** The server answers with the new goal, which lays the tab out again; only a refusal needs an answer here. */
    private void target(ElevatorGoal.Next next) {
        this.targetRefused = false;
        this.nextGoals.forEach(row -> row.active = false);
        ProgressionWebSession.INSTANCE.requestTarget(next.key(), accepted -> {
            this.targetRefused = !accepted;
            this.nextGoals.forEach(row -> row.active = true);
        });
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!this.menu.goal().equals(this.laidOut)) {
            this.launchPacketSent = false;
            this.targetRefused = false;
            rebuildWidgets();
        } else if (moduleStage() != this.laidOutStage) {
            rebuildWidgets();
        }
    }

    /** Opens the build tab ({@code true}) or the goal tab; for tutorials and screenshots. */
    public void showBuildTab(boolean build) {
        this.buildTab = build;
        syncTab();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = mouseX - leftPos;
        double y = mouseY - topPos;
        if (button == 0 && y >= TAB_Y && y < TAB_Y + ArfKit.TAB_H) {
            if (x >= goalTabX && x < goalTabX + goalTabW) {
                showBuildTab(false);
                return true;
            }
            if (x >= buildTabX && x < buildTabX + buildTabW) {
                showBuildTab(true);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public int[] tutorialWidget(String id) {
        return switch (id) {
            case "launch" -> launchButton != null && launchButton.visible ? bounds(launchButton) : null;
            case "build" -> buildButton != null && buildButton.visible ? bounds(buildButton) : null;
            case "deliver" -> deliverButton != null && deliverButton.visible ? bounds(deliverButton) : null;
            case "build_tab" -> tabBounds(buildTabX, buildTabW);
            default -> null;
        };
    }

    @Override
    public Guidance tutorialGuidance(String id, @Nullable String milestone) {
        return switch (id) {
            case "launch" -> launchGuidance(milestone);
            case "build" -> buildGuidance();
            default -> Guidance.NONE;
        };
    }

    private Guidance launchGuidance(@Nullable String milestone) {
        ArfforniaApiDtos.MilestoneDetails goal = this.menu.details();
        if (goal == null && milestone != null && this.laidOut.kind() == ElevatorGoal.Kind.CHOOSE) {
            return new Guidance(List.of(), Component.translatable("gui.arffornia.space_elevator.guide.other_goal"));
        }
        if (goal == null || this.launchPacketSent || !this.menu.blockEntity.deliveriesOpen()) {
            return Guidance.NONE;
        }
        if (buildTab) {
            return new Guidance(List.of(tabBounds(goalTabX, goalTabW)), Component.translatable("gui.arffornia.space_elevator.guide.goal_tab"));
        }
        if (milestone != null && goal.key() != null && !milestone.equals(goal.key())) {
            return new Guidance(List.of(), Component.translatable("gui.arffornia.space_elevator.guide.other_goal"));
        }
        if (canLaunch()) {
            return new Guidance(List.of(bounds(launchButton)), Component.translatable("gui.arffornia.space_elevator.guide.launch"));
        }
        List<Need> needs = new ArrayList<>();
        for (ArfforniaApiDtos.MilestoneRequirement requirement : goal.requirements()) {
            needs.add(new Need(SpaceElevatorBlockEntity.requiredItem(requirement.itemId()), requirement.amount(),
                    SpaceElevatorMenu.DETAILS_Y + needs.size() * 18));
        }
        return missingGuidance(needs, "gui.arffornia.space_elevator.guide.get_items");
    }

    private Guidance buildGuidance() {
        int next = this.menu.blockEntity.phase() + 1;
        if (next > ElevatorPhases.LAST) {
            return Guidance.NONE;
        }
        if (!buildTab) {
            return new Guidance(List.of(tabBounds(buildTabX, buildTabW)), Component.translatable("gui.arffornia.space_elevator.guide.build_tab"));
        }
        if (this.menu.blockEntity.stillNeeded().isEmpty()) {
            return new Guidance(List.of(bounds(buildButton)), Component.translatable("gui.arffornia.space_elevator.guide.build"));
        }
        List<Need> needs = new ArrayList<>();
        for (ElevatorPhases.Cost cost : ElevatorPhases.cost(next)) {
            needs.add(new Need(cost.item(), cost.count(), BUILD_ROW_Y + needs.size() * BUILD_ROW_H));
        }
        return missingGuidance(needs, "gui.arffornia.space_elevator.guide.gather");
    }

    /** One line of what the shown tab asks for; {@code rowY} is where it is drawn. */
    private record Need(@Nullable Item item, int count, int rowY) {
    }

    /** The player's own stacks still to put in; when they hold none, the lines that are short. */
    private Guidance missingGuidance(List<Need> needs, String withoutItems) {
        List<Need> missing = needs.stream().filter(need -> need.item() == null || this.menu.blockEntity.countItems(need.item()) < need.count()).toList();
        List<int[]> stacks = new ArrayList<>();
        for (Slot slot : this.menu.slots) {
            if (slot.container instanceof Inventory && missing.stream().anyMatch(need -> need.item() != null && slot.getItem().is(need.item()))) {
                stacks.add(new int[] {leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18});
            }
        }
        if (!stacks.isEmpty()) {
            return new Guidance(stacks, Component.translatable("gui.arffornia.space_elevator.guide.put_in"));
        }
        int x = SpaceElevatorMenu.SIDE_X + 7;
        return new Guidance(missing.stream().map(need -> new int[] {leftPos + x, topPos + need.rowY() - 1, SpaceElevatorMenu.UNLOCKS_X - 7 - x, 18}).toList(),
                Component.translatable(withoutItems));
    }

    private boolean canLaunch() {
        return this.menu.blockEntity.deliveriesOpen() && !this.launchPacketSent && this.menu.blockEntity.areRequirementsMet(this.menu.details());
    }

    private int[] tabBounds(int x, int w) {
        return new int[] {leftPos + x, topPos + TAB_Y, w, ArfKit.TAB_H};
    }

    private static int[] bounds(ArfButton button) {
        return new int[] {button.getX(), button.getY(), button.getWidth(), button.getHeight()};
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        ArfKit.panel(g, leftPos, topPos, STORAGE_W, imageHeight);
        ArfKit.panel(g, leftPos + SpaceElevatorMenu.SIDE_X, topPos, SIDE_W, imageHeight);
        ArfKit.slots(g, leftPos, topPos, menu.slots);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean open = this.menu.blockEntity.deliveriesOpen();
        this.launchButton.active = canLaunch();
        if (this.tooltipShowsClosed != !open) {
            this.tooltipShowsClosed = !open;
            this.launchButton.setTooltip(open ? null : Tooltip.create(Component.translatable("gui.arffornia.space_elevator.launch_closed",
                    ElevatorPhases.name(ElevatorPhases.DELIVERY_PHASE))));
        }
        this.buildButton.visible = buildTab && this.menu.blockEntity.phase() < ElevatorPhases.LAST;
        this.deliverButton.visible = buildTab && canDeliver();
        this.buildButton.active = this.menu.blockEntity.stillNeeded().isEmpty();
        super.render(g, mouseX, mouseY, partialTick);
        if (buildTab) {
            renderBuildTooltip(g, mouseX - leftPos, mouseY - topPos, mouseX, mouseY);
        }
        this.renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        ArfKit.containerTitle(g, Component.translatable("gui.arffornia.space_elevator.inventory"), 8, 5, STORAGE_W - 16);
        ArfKit.label(g, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, SIDE_W - 16);
        boolean hoverGoal = isHovering(goalTabX, TAB_Y, goalTabW, ArfKit.TAB_H, mouseX, mouseY);
        boolean hoverBuild = isHovering(buildTabX, TAB_Y, buildTabW, ArfKit.TAB_H, mouseX, mouseY);
        ArfKit.tabRule(g, SpaceElevatorMenu.SIDE_X + 8, TAB_Y, SIDE_W - 16);
        ArfKit.tab(g, goalTabX, TAB_Y, goalTabW, goalTabLabel(), !buildTab, hoverGoal);
        ArfKit.tab(g, buildTabX, TAB_Y, buildTabW, buildTabLabel(), buildTab, hoverBuild);
        if (buildTab) {
            renderBuild(g);
        } else {
            renderGoal(g);
        }
    }

    private void renderGoal(GuiGraphics g) {
        int x = SpaceElevatorMenu.SIDE_X + 8;
        ArfforniaApiDtos.MilestoneDetails details = this.menu.details();
        if (details == null) {
            renderNoGoal(g, x);
            return;
        }
        Component stage = Component.translatable("gui.arffornia.space_elevator.stage",
                details.stageNumber() != null
                        ? Component.translatable("gui.arffornia.space_elevator.stage_number", details.stageNumber())
                        : Component.translatable("gui.arffornia.space_elevator.stage_unknown"));
        int tabsEnd = buildTabX + buildTabW + 4;
        int badgeW = ArfKit.snap(ArfKit.width(stage, ArfKit.Font.LABEL, ArfKit.CAPTION) + ArfTokens.SPACE_3);
        int right = SpaceElevatorMenu.SIDE_X + SIDE_W - 8;
        if (right - badgeW >= tabsEnd) {
            ArfKit.badge(g, stage, right - badgeW, TAB_Y + 2, ArfTokens.SECOND);
        }
        Component name = ArfKit.fit(Component.translatable("gui.arffornia.space_elevator.milestone", details.name()), ArfKit.Font.DISPLAY,
                ArfKit.TITLE, SIDE_W - 16);
        ArfKit.text(g, name, ArfKit.Font.DISPLAY, ArfKit.TITLE, x, NAME_Y, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);

        ArfKit.label(g, Component.translatable("gui.arffornia.space_elevator.requirements"), x, LABEL_Y, SpaceElevatorMenu.UNLOCKS_X - x - 8);
        ArfKit.label(g, Component.translatable("gui.arffornia.space_elevator.unlocks"), SpaceElevatorMenu.UNLOCKS_X - 1, LABEL_Y, 72);
        for (int i = 0; i < Math.min(details.requirements().size(), 3); i++) {
            ArfforniaApiDtos.MilestoneRequirement req = details.requirements().get(i);
            Item item = SpaceElevatorBlockEntity.requiredItem(req.itemId());
            renderProgress(g, item == null ? 0 : this.menu.blockEntity.countItems(item), req.amount(), x, SpaceElevatorMenu.DETAILS_Y + i * 18);
        }
    }

    private void renderNoGoal(GuiGraphics g, int x) {
        ElevatorGoal goal = this.laidOut;
        String key = "gui.arffornia.space_elevator." + switch (goal.kind()) {
            case CHOOSE -> targetRefused ? "refused" : "choose";
            case TOUR -> "tour";
            case TARGET, UNAVAILABLE -> "unavailable";
        };
        ArfKit.text(g, ArfKit.fit(Component.translatable(key), ArfKit.Font.DISPLAY, ArfKit.TITLE, SIDE_W - 16), ArfKit.Font.DISPLAY, ArfKit.TITLE,
                x, NO_GOAL_TITLE_Y, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
        if (goal.next().isEmpty()) {
            ArfKit.lines(g, ArfKit.wrap(Component.translatable(key + "_body"), ArfKit.Font.BODY, ArfKit.CAPTION, SIDE_W - 16, 4), ArfKit.CAPTION, 12,
                    x, LABEL_Y, ArfTokens.TEXT);
        }
    }

    private void renderBuild(GuiGraphics g) {
        int x = SpaceElevatorMenu.SIDE_X + 8;
        if (this.menu.module() != null) {
            renderModule(g, x, this.menu.moduleWithStorage());
            return;
        }
        int phase = this.menu.blockEntity.phase();
        if (phase >= ElevatorPhases.LAST) {
            ArfKit.text(g, ArfKit.fit(Component.translatable("gui.arffornia.space_elevator.complete"), ArfKit.Font.DISPLAY, ArfKit.TITLE, SIDE_W - 16),
                    ArfKit.Font.DISPLAY, ArfKit.TITLE, x, NAME_Y, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
            List<net.minecraft.network.chat.FormattedText> lines = ArfKit.wrap(Component.translatable("gui.arffornia.space_elevator.complete_body"),
                    ArfKit.Font.BODY, ArfKit.CAPTION, SIDE_W - 16, 4);
            ArfKit.lines(g, lines, ArfKit.CAPTION, 12, x, LABEL_Y, ArfTokens.TEXT);
            return;
        }
        int next = phase + 1;
        Component title = ArfKit.fit(Component.translatable("gui.arffornia.space_elevator.phase_title", ElevatorPhases.name(next), next, ElevatorPhases.LAST),
                ArfKit.Font.DISPLAY, ArfKit.TITLE, SIDE_W - 16);
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, ArfKit.TITLE, x, NAME_Y, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
        List<ElevatorPhases.Cost> costs = ElevatorPhases.cost(next);
        for (int i = 0; i < costs.size(); i++) {
            ElevatorPhases.Cost cost = costs.get(i);
            int y = BUILD_ROW_Y + i * BUILD_ROW_H;
            g.renderItem(new ItemStack(cost.item()), x, y);
            renderProgress(g, this.menu.blockEntity.countItems(cost.item()), cost.count(), x, y);
        }
        int column = SpaceElevatorMenu.UNLOCKS_X - 1;
        ArfKit.label(g, Component.translatable("gui.arffornia.space_elevator.opens"), column, LABEL_Y, 72);
        List<net.minecraft.network.chat.FormattedText> opens = ArfKit.wrap(Component.translatable("gui.arffornia.space_elevator.opens." + next),
                ArfKit.Font.BODY, ArfKit.CAPTION, 72, 3);
        ArfKit.lines(g, opens, ArfKit.CAPTION, 11, column, LABEL_Y + 12, ArfTokens.TEXT);
    }

    /** Parts still to deliver come first, so a module longer than the panel never hides what is missing. */
    private static List<StageModule.Part> shownParts(StageModule module) {
        return module.parts().stream().sorted(Comparator.comparing(part -> part.missing() == 0)).limit(MODULE_ROWS).toList();
    }

    private void renderModule(GuiGraphics g, int x, StageModule module) {
        ArfKit.text(g, ArfKit.fit(Component.translatable("gui.arffornia.space_elevator.module", module.stage()), ArfKit.Font.DISPLAY, ArfKit.TITLE, SIDE_W - 16),
                ArfKit.Font.DISPLAY, ArfKit.TITLE, x, NAME_Y, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
        List<StageModule.Part> parts = shownParts(module);
        for (int i = 0; i < parts.size(); i++) {
            Item item = SpaceElevatorBlockEntity.requiredItem(parts.get(i).item());
            int y = BUILD_ROW_Y + i * BUILD_ROW_H;
            g.renderItem(item == null ? ItemStack.EMPTY : new ItemStack(item), x, y);
            renderProgress(g, parts.get(i).delivered(), parts.get(i).count(), x, y);
        }
        int column = SpaceElevatorMenu.UNLOCKS_X - 1;
        ArfKit.label(g, Component.translatable("gui.arffornia.space_elevator.milestones"), column, LABEL_Y, 72);
        ArfKit.text(g, Component.translatable("gui.arffornia.progress_count", Math.min(module.done(), module.milestonesNeeded()), module.milestonesNeeded()),
                ArfKit.Font.LABEL, ArfKit.CAPTION, column, LABEL_Y + 11,
                module.milestonesMissing() == 0 ? ArfTokens.SECOND_TEXT : ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.progress(g, column, LABEL_Y + 23, 72, 4, module.milestonesNeeded() == 0 ? 1 : Math.min(1, module.done() / (float) module.milestonesNeeded()));
        if (parts.size() == 1) {
            // One item leaves room for words; with more, the tooltips tell.
            Item item = SpaceElevatorBlockEntity.requiredItem(parts.getFirst().item());
            if (item != null) {
                ArfKit.text(g, ArfKit.fit(item.getDescription(), ArfKit.Font.BODY, ArfKit.CAPTION, 82), ArfKit.Font.BODY, ArfKit.CAPTION, x, BUILD_ROW_Y + BUILD_ROW_H + 2,
                        ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            }
            if (canDeliver()) {
                ArfKit.lines(g, ArfKit.wrap(Component.translatable("gui.arffornia.space_elevator.module_opens"), ArfKit.Font.BODY, ArfKit.CAPTION, 82, 3),
                        ArfKit.CAPTION, 11, x, BUILD_ROW_Y + BUILD_ROW_H + 15, ArfTokens.SECOND_TEXT);
            }
        }
        if (!canDeliver() && !module.parts().isEmpty()) {
            String state = module.milestonesMissing() > 0 ? "gui.arffornia.space_elevator.module_done" : "gui.arffornia.space_elevator.module_complete";
            ArfKit.lines(g, ArfKit.wrap(Component.translatable(state), ArfKit.Font.BODY, ArfKit.CAPTION, 72, 3),
                    ArfKit.CAPTION, 11, column, LABEL_Y + 34, ArfTokens.TEXT);
        }
    }

    private void renderBuildTooltip(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int phase = this.menu.blockEntity.phase();
        List<Item> shown = this.menu.module() != null ? shownParts(this.menu.moduleWithStorage()).stream().map(part -> SpaceElevatorBlockEntity.requiredItem(part.item())).toList()
                : phase >= ElevatorPhases.LAST ? List.of() : ElevatorPhases.cost(phase + 1).stream().map(ElevatorPhases.Cost::item).toList();
        int left = SpaceElevatorMenu.SIDE_X + 8;
        for (int i = 0; i < shown.size(); i++) {
            int top = BUILD_ROW_Y + i * BUILD_ROW_H;
            if (shown.get(i) != null && x >= left && x < left + 16 && y >= top && y < top + 16) {
                g.renderTooltip(this.font, new ItemStack(shown.get(i)), mouseX, mouseY);
            }
        }
    }

    private void renderProgress(GuiGraphics g, int have, int need, int x, int y) {
        boolean done = have >= need;
        Component progressText = Component.translatable("gui.arffornia.progress_count", Math.min(have, need), need);
        int textX = x + 20;
        int barW = SpaceElevatorMenu.UNLOCKS_X - 8 - textX;
        ArfKit.text(g, ArfKit.fit(progressText, ArfKit.Font.LABEL, ArfKit.CAPTION, barW), ArfKit.Font.LABEL, ArfKit.CAPTION, textX, y - 1,
                done ? ArfTokens.SECOND_TEXT : ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.progress(g, textX, y + 11, barW, 4, need > 0 ? Math.min(1, have / (float) need) : 1);
    }
}
