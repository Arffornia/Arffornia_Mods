package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauPort;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.KitContainerScreen;
import fr.thegostsniperfr.arffornia.client.gui.MachineFrame;
import fr.thegostsniperfr.arffornia.client.gui.MachineFrame.Rect;
import fr.thegostsniperfr.arffornia.client.gui.PixelButton;
import fr.thegostsniperfr.arffornia.client.gui.PixelText;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.mixin.SlotPositionAccessor;
import fr.thegostsniperfr.arffornia.client.rocket.LaunchStrip;
import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import fr.thegostsniperfr.arffornia.client.rocket.RocketMiniature;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost;
import fr.thegostsniperfr.arffornia.client.web.ProgressionWebSession;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.network.ServerboundBuildElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundDeliverModulePacket;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTeamColourPacket;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.LaunchState;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The launch console, on the Smelter's plan ({@link ConsoleLayout}): the goal and what it unlocks, the site in 3D as it
 * stands, what is still to load, and one main button that builds, launches or chooses. Two tabs, the goal's and the
 * site's. Choosing a goal shows what it unlocks and asks for before anything is decided.
 */
public class SpaceElevatorScreen extends KitContainerScreen<SpaceElevatorMenu> implements TutorialWidgetHost {
    private static final int INSET = 6, GOAL_ROW = NextGoalButton.H + 1, MIN_GOALS = 2, SLOT_GRID = ArfKit.SLOT, MAX_ASKED = 10, TOOLTIP_UNLOCKS = 8;
    private static final int PAD = 8;
    /** One thing asked for while choosing: its icon and how many. */
    private static final int ASKED_W = 40, ASKED_H = 17;

    /** One thing asked for. */
    private record Card(@Nullable Item item, int given, int asked) {
        Component name() {
            return item == null ? Component.empty() : item.getDescription();
        }

        boolean isDone() {
            return given >= asked;
        }

        float share() {
            return asked == 0 ? 1 : given / (float) asked;
        }
    }

    /** How far the shown tab is, in words and as a bar. */
    private record Status(Component text, int colour, float share) {
    }

    /** An item drawn outside the slots, for its tooltip; {@code at} in panel coordinates. */
    private record Spot(Rect at, ItemStack stack) {
    }

    private final RocketMiniature miniature = new RocketMiniature();
    private final List<Spot> spots = new ArrayList<>();
    private ConsoleLayout L;
    /** {@link #L} for the goal tab, its list lowered by the module's line when that comes first. */
    private ConsoleLayout goalL;
    private final ScrollList unlocks = new ScrollList(), cardRows = new ScrollList(), nextRows = new ScrollList();
    private ConsoleLayout.Rows shownRows = new ConsoleLayout.Rows(ConsoleLayout.ROW, 1, false);
    private final List<NextGoalButton> nextGoals = new ArrayList<>();
    private ArfButton launchButton, buildButton, deliverButton, depositButton, changeButton, chooseButton, moduleButton, otherButton, surplusButton;
    private ColourButton colourButton;
    private final List<ColourSwatch> swatches = new ArrayList<>();
    private boolean isPainting;
    @Nullable
    private StageModule laidOutModule;
    private boolean isLaunchSent;
    private ElevatorGoal laidOut;
    @Nullable
    private ElevatorGoal.Next picked;
    private boolean isChanging;
    private boolean isRefused;
    private boolean buildTab;
    private boolean wasFirstGoalDue;
    /** What the Launch button's tooltip is about. */
    @Nullable
    private LaunchState.Kind explained;
    private int goalTabX, goalTabW, buildTabX, buildTabW, tabY;

    /** A goal the quay can take comes before the rest of the build: it is what the goal line sends the player here for. */
    static boolean opensOnBuild(int phase, boolean hasGoal, boolean isFirstGoalDue) {
        return phase < ElevatorPhases.DELIVERY_PHASE || phase < ElevatorPhases.LAST && !hasGoal && !isFirstGoalDue;
    }

    /** What the goal tab says about the module the Elevator can take. */
    enum ModuleWord {
        NONE,
        /** Its parts are long to make: the team hears of them from the stage's start, under its goals. */
        ANY_TIME,
        /** Only the module opens the next stage now: it comes before the goals still free. */
        NOW
    }

    static ModuleWord moduleWord(@Nullable StageModule module) {
        return module == null || module.isDelivered() ? ModuleWord.NONE : module.isLastStep() ? ModuleWord.NOW : ModuleWord.ANY_TIME;
    }

    public SpaceElevatorScreen(SpaceElevatorMenu pMenu, Inventory pPlayerInventory, Component pTitle) {
        super(pMenu, pPlayerInventory, pTitle);
        this.wasFirstGoalDue = isFirstGoalDue();
        this.buildTab = opensOnBuild(pMenu.blockEntity.phase(), pMenu.details() != null, wasFirstGoalDue);
    }

    @Override
    protected void init() {
        this.L = ConsoleLayout.fit(width, height);
        this.imageWidth = L.width();
        this.imageHeight = L.height();
        super.init();
        this.topPos = ArfKit.clearOfSidebar(this.leftPos, this.topPos, this.imageHeight, this.height);
        if (isUnderSidebar() && width - imageWidth >= ArfKit.SIDEBAR_W + 2) {
            leftPos = ArfKit.SIDEBAR_W + 2;
        }
        placeInventory();
        this.laidOut = this.menu.goal();
        this.laidOutModule = this.menu.module();
        this.goalL = moduleWord(this.laidOutModule) == ModuleWord.NOW && !standsModuleForGoals() ? L.below(moduleLines().size() * PixelText.LINE + 3) : L;
        // The buttons are made again, without their tooltips.
        this.explained = null;
        this.launchButton = button(L.primary(), "launch", ArfKit.Variant.PRIMARY, () -> {
            PacketDistributor.sendToServer(new ServerboundLaunchElevatorPacket(this.menu.blockEntity.getBlockPos()));
            this.isLaunchSent = true;
            if (!TutorialSandbox.isSandboxId(this.menu.blockEntity.getLinkedProgressionId())) {
                if (!isBuilding()) {
                    RocketClient.watchNextLaunch();
                }
                onClose();
            }
        });
        this.buildButton = button(L.primary(), "build", ArfKit.Variant.PRIMARY,
                () -> PacketDistributor.sendToServer(new ServerboundBuildElevatorPacket(this.menu.blockEntity.getBlockPos())));
        this.deliverButton = button(L.primary(), "deliver", ArfKit.Variant.PRIMARY,
                () -> PacketDistributor.sendToServer(new ServerboundDeliverModulePacket(this.menu.blockEntity.getBlockPos())));
        this.deliverButton.setTooltip(Tooltip.create(Component.translatable("gui.arffornia.space_elevator.deliver_tooltip")));
        this.chooseButton = button(L.primary(), "target", ArfKit.Variant.PRIMARY, this::choose);
        this.moduleButton = button(L.primary(), "see_module", ArfKit.Variant.PRIMARY, () -> showBuildTab(true));
        this.depositButton = button(L.secondary(), "deposit", ArfKit.Variant.SECONDARY, () -> press(SpaceElevatorMenu.DEPOSIT_ALL));
        this.depositButton.setTooltip(Tooltip.create(Component.translatable("gui.arffornia.space_elevator.deposit_tooltip")));
        this.surplusButton = button(L.secondary(), "take_back", ArfKit.Variant.SECONDARY, () -> press(SpaceElevatorMenu.TAKE_BACK));
        this.surplusButton.setTooltip(Tooltip.create(Component.translatable("gui.arffornia.space_elevator.take_back_tooltip")));
        this.otherButton = button(L.secondary(), otherLabel(), ArfKit.Variant.SECONDARY, this::keepOrOpenGraph);
        this.changeButton = button(changeBounds(), "change", ArfKit.Variant.SECONDARY, () -> change(true));
        placeColours();
        this.nextGoals.clear();
        List<ElevatorGoal.Next> next = this.laidOut.next();
        if (picked == null || next.stream().noneMatch(goal -> goal.key().equals(picked.key()))) {
            picked = next.isEmpty() ? null : next.getFirst();
        }
        Rect list = listArea(goalL);
        int all = goalL.listRows(GOAL_ROW, 0), beside = moduleWord(this.laidOutModule) == ModuleWord.ANY_TIME ? goalL.listRows(GOAL_ROW, moduleLines().size() * PixelText.LINE + 3) : all;
        int rows = beside >= Math.min(MIN_GOALS, next.size()) ? beside : all, rowW = list.w() - (next.size() > rows ? ScrollList.BAR_W + 3 : 0);
        next.forEach(goal -> this.nextGoals.add(addRenderableWidget(new NextGoalButton(leftPos + list.x(), topPos + list.y(), rowW, goal, this::pick))));
        this.nextRows.place(list.x(), list.y(), list.w(), rows, GOAL_ROW, next.size());
        this.goalTabW = tabWidth(goalTabLabel());
        this.buildTabW = tabWidth(buildTabLabel());
        this.buildTabX = L.width() - PAD - buildTabW;
        this.goalTabX = buildTabX - goalTabW;
        this.tabY = L.header() + 1 - ArfKit.TAB_H;
        sync();
    }

    private ArfButton button(Rect at, String key, ArfKit.Variant variant, Runnable action) {
        return addRenderableWidget(new PixelButton(leftPos + at.x(), topPos + at.y(), at.w(), at.h(), Component.translatable("gui.arffornia.space_elevator." + key), variant,
                pressed -> action.run()));
    }

    /** In the corner of the site's picture, which shows the colour at once; two columns leave the rocket in sight. */
    private void placeColours() {
        int right = leftPos + L.view().right() - 3, top = topPos + L.view().y() + 3, pitch = ColourSwatch.SIZE + 1;
        this.colourButton = addRenderableWidget(new ColourButton(right, top, !L.compact(), this.menu.blockEntity, pressed -> showColours(!isPainting)));
        this.swatches.clear();
        TeamColour[] colours = TeamColour.values();
        for (int i = 0; i < colours.length; i++) {
            this.swatches.add(addRenderableWidget(new ColourSwatch(right - (2 - i % 2) * pitch + 1, top + ColourButton.H + 2 + i / 2 * pitch, colours[i], this::paint)));
        }
    }

    /** Opens or closes the colours; also for screenshots. */
    public void showColours(boolean shown) {
        this.isPainting = shown;
        sync();
    }

    private void paint(TeamColour colour) {
        PacketDistributor.sendToServer(new ServerboundTeamColourPacket(this.menu.blockEntity.getBlockPos(), colour.ordinal()));
        showColours(false);
    }

    private static int tabWidth(Component label) {
        return ArfKit.snap(PixelText.width(label) + 2 * ArfTokens.SPACE_2);
    }

    /** The inventory goes into the drawer; only this client's copy of the slots moves. */
    private void placeInventory() {
        int first = this.menu.slots.size() - Inventory.INVENTORY_SIZE;
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            SlotPositionAccessor slot = (SlotPositionAccessor) this.menu.slots.get(first + i);
            slot.arffornia$setX(L.inventoryX() + i % 9 * ArfKit.SLOT);
            slot.arffornia$setY(L.inventoryY() + (i < 27 ? i / 9 * ArfKit.SLOT : 58));
        }
    }

    /** Whether FTB Library's corner icons cover the panel's top left. */
    private boolean isUnderSidebar() {
        return topPos < ArfKit.SIDEBAR_H && leftPos < ArfKit.SIDEBAR_W;
    }

    private int titleX() {
        return isUnderSidebar() ? ArfKit.SIDEBAR_W + 2 - leftPos : PAD;
    }

    /** The title's width, 0 where the header has no room for it whole. */
    private int titleWidth() {
        int w = PixelText.width(say("title"));
        return titleX() + w <= goalTabX - 2 ? w : 0;
    }

    @Override
    public Rect2i freeCorner() {
        int x = leftPos + L.drawer().right(), y = topPos + L.bodyHeight(), leftRoom = leftPos + L.drawer().x();
        return leftRoom > width - x ? new Rect2i(0, y, leftRoom, height - y) : new Rect2i(x, y, width - x, height - y);
    }

    private ConsoleLayout listed() {
        return buildTab ? L : goalL;
    }

    private Rect listArea() {
        return listArea(listed());
    }

    private static Rect listArea(ConsoleLayout at) {
        return new Rect(at.main().x() + INSET, at.listY(), at.main().w() - 2 * INSET, at.main().bottom() - at.listY());
    }

    /** Under the goal's name in its card; without that card, at the end of the list's title. */
    private Rect changeBounds() {
        Rect side = L.side();
        if (side == null) {
            int w = PixelText.width(Component.translatable("gui.arffornia.space_elevator.change")) + 10;
            return new Rect(L.main().right() - 3 - w, goalL.main().y() + 2, w, 14);
        }
        return new Rect(side.x() + INSET, side.y() + 18 + goalNameLines().size() * PixelText.LINE + 2, side.w() - 2 * INSET, 15);
    }

    private List<FormattedText> goalNameLines() {
        ArfforniaApiDtos.MilestoneDetails details = this.menu.details();
        Component name = details != null ? WebsiteText.of(details.name()) : Component.translatable("gui.arffornia.space_elevator." + switch (this.menu.goal().kind()) {
            case TOUR -> "tour";
            case UNAVAILABLE -> "unavailable";
            default -> "none";
        });
        return PixelText.wrap(name, 112 - 2 * INSET, 4);
    }

    private void press(int id) {
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
    }

    private void keepOrOpenGraph() {
        if (isChanging || sendsToGoals()) {
            change(!isChanging);
        } else {
            // The graph is no container screen: left open behind it, the menu would make the inventory ignore clicks.
            this.minecraft.player.closeContainer();
            WebProgression.open();
        }
    }

    private void change(boolean changing) {
        this.isChanging = changing;
        this.isRefused = false;
        rebuildWidgets();
    }

    private void pick(ElevatorGoal.Next goal) {
        this.picked = goal;
        this.unlocks.scrollTo(0);
    }

    /** The server answers with the new goal, which lays the tab out again; only a refusal needs an answer here. */
    private void choose() {
        this.isRefused = false;
        this.chooseButton.active = false;
        ProgressionWebSession.INSTANCE.requestTarget(picked.key(), accepted -> {
            this.isRefused = !accepted;
            this.chooseButton.active = true;
        });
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

    private boolean canDeliver() {
        return this.menu.module() != null && !this.menu.module().isDelivered();
    }

    private boolean isBuilding() {
        return this.menu.blockEntity.phase() < ElevatorPhases.LAST;
    }

    private boolean isFirstGoalDue() {
        return SyncedProgressionState.isFirstGoalDue(this.menu.blockEntity.getLinkedProgressionId(), this.menu.blockEntity.phase());
    }

    /** The goal tab lists goals to choose from: the team has none, or wants another. */
    private boolean isChoosing() {
        return !buildTab && (isChanging || this.laidOut.kind() == ElevatorGoal.Kind.CHOOSE);
    }

    private boolean sendsToModule() {
        return !buildTab && standsModuleForGoals();
    }

    /** Whether the goal tab, shown or not, has the module where the goals would be. */
    private boolean standsModuleForGoals() {
        return !isChanging && this.laidOut.kind() == ElevatorGoal.Kind.CHOOSE && moduleWord(this.menu.module()) == ModuleWord.NOW;
    }

    /** The second button shows the goals still free. */
    private boolean sendsToGoals() {
        return standsModuleForGoals() && !this.laidOut.next().isEmpty();
    }

    private String otherLabel() {
        return sendsToGoals() ? "free_goals" : !isChanging ? "open_graph" : this.laidOut.kind() == ElevatorGoal.Kind.CHOOSE ? "tab.noyau" : "keep";
    }

    /** What the module still misses, for the goal tab. */
    private Component moduleLine() {
        Component missing = NoyauPort.missingParts(this.menu.moduleWithStorage());
        return missing.getString().isEmpty() ? say("module_here")
                : say(sendsToGoals() ? "module_first_body" : moduleWord(this.menu.module()) == ModuleWord.NOW ? "module_now" : "module_any_time", missing);
    }

    private List<FormattedText> moduleLines() {
        return PixelText.wrap(moduleLine(), L.main().w() - 2 * INSET, 4);
    }

    private boolean showsGoal() {
        return !buildTab && !isChanging && this.menu.details() != null;
    }

    private boolean holdsWanted() {
        List<Want> wants = this.menu.wants();
        return this.menu.slots.stream().anyMatch(slot -> slot.container instanceof Inventory && Want.missing(wants, slot.getItem().getItem()) > 0);
    }

    private void sync() {
        boolean choosing = isChoosing();
        LaunchState.Kind launch = this.menu.launchState().kind();
        this.launchButton.visible = !buildTab && !choosing;
        this.launchButton.active = canLaunch();
        if (this.explained != launch) {
            this.explained = launch;
            Component reason = launchReason(launch);
            this.launchButton.setTooltip(reason == null ? null : Tooltip.create(reason));
        }
        this.buildButton.visible = buildTab && isBuilding();
        this.buildButton.active = this.menu.blockEntity.stillNeeded().isEmpty();
        this.deliverButton.visible = buildTab && canDeliver();
        this.depositButton.active = holdsWanted();
        boolean loads = this.launchButton.visible || this.buildButton.visible;
        this.surplusButton.visible = loads && !this.depositButton.active && this.menu.hasSurplus();
        this.depositButton.visible = loads && !this.surplusButton.visible;
        this.changeButton.visible = !buildTab && !isChanging && this.laidOut.kind() != ElevatorGoal.Kind.CHOOSE && !this.laidOut.next().isEmpty();
        this.chooseButton.visible = choosing && picked != null && !sendsToModule();
        this.moduleButton.visible = sendsToModule();
        this.otherButton.visible = choosing && (isChanging || sendsToGoals() || WebProgression.isAvailable());
        // Before the tower there is nothing to paint, and a lesson's site is nobody's.
        this.colourButton.visible = this.menu.blockEntity.phase() >= ElevatorPhases.TOWER && !showsGoalCardOverTheSite()
                && !TutorialSandbox.isSandboxId(this.menu.blockEntity.getLinkedProgressionId());
        for (int i = 0; i < swatches.size(); i++) {
            swatches.get(i).visible = isPainting && colourButton.visible;
            swatches.get(i).isWorn = this.menu.blockEntity.colour().ordinal() == i;
        }
        for (int i = 0; i < nextGoals.size(); i++) {
            NextGoalButton row = nextGoals.get(i);
            int y = nextRows.rowY(i);
            row.visible = choosing && !sendsToModule() && y >= 0;
            row.isPicked = picked != null && picked.equals(this.laidOut.next().get(i));
            row.setY(topPos + y);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (isFirstGoalDue() != wasFirstGoalDue) {
            wasFirstGoalDue = !wasFirstGoalDue;
            if (wasFirstGoalDue) {
                showBuildTab(false);
            }
        }
        if (!this.menu.goal().equals(this.laidOut)) {
            this.isLaunchSent = false;
            this.isRefused = false;
            this.isChanging = false;
            this.unlocks.scrollTo(0);
            this.cardRows.scrollTo(0);
            rebuildWidgets();
        } else if (!Objects.equals(this.menu.module(), this.laidOutModule)) {
            rebuildWidgets();
        }
    }

    /** Opens the build tab ({@code true}) or the goal tab; for tutorials and screenshots. */
    public void showBuildTab(boolean build) {
        this.buildTab = build;
        this.cardRows.scrollTo(0);
        this.unlocks.scrollTo(0);
        sync();
    }

    /** For the demo's pilot. */
    public boolean showsBuildTab() {
        return buildTab;
    }

    /** Whether {@code widget} is a row of the goal list; for the demo's pilot. */
    public static boolean isGoalRow(AbstractWidget widget) {
        return widget instanceof NextGoalButton;
    }

    /** Lists the other goals, as the Change button does; for screenshots. */
    public void showOtherGoals() {
        change(true);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = mouseX - leftPos, y = mouseY - topPos;
        if (button == 0) {
            if (y >= tabY && y < tabY + ArfKit.TAB_H && x >= goalTabX && x < buildTabX + buildTabW) {
                showBuildTab(x >= buildTabX);
                return true;
            }
            if (unlocks.pressed(x, y) || shownCards() != null && cardRows.pressed(x, y) || isChoosing() && nextRows.pressed(x, y)) {
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        double y = mouseY - topPos;
        return unlocks.dragged(y) || cardRows.dragged(y) || nextRows.dragged(y) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        unlocks.released();
        cardRows.released();
        nextRows.released();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double x = mouseX - leftPos, y = mouseY - topPos;
        return unlocks.scrolled(x, y, scrollY) || shownCards() != null && cardRows.scrolled(x, y, scrollY) || isChoosing() && nextRows.scrolled(x, y, scrollY)
                || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public int[] tutorialWidget(String id) {
        return switch (id) {
            case "launch" -> launchButton != null && launchButton.visible ? bounds(launchButton) : null;
            case "choose" -> chooseButton != null && chooseButton.visible ? bounds(chooseButton) : null;
            case "build" -> buildButton != null && buildButton.visible ? bounds(buildButton) : null;
            case "deliver" -> deliverButton != null && deliverButton.visible ? bounds(deliverButton) : null;
            case "build_tab" -> tabBounds(buildTabX, buildTabW);
            case "goal_tab" -> tabBounds(goalTabX, goalTabW);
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
        if (goal == null || isChanging || this.isLaunchSent || !this.menu.blockEntity.deliveriesOpen()) {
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
        LaunchState.Kind kind = this.menu.launchState().kind();
        if (kind == LaunchState.Kind.LOADING || kind == LaunchState.Kind.AWAY && this.menu.blockEntity.areRequirementsMet(goal)) {
            return new Guidance(List.of(), Component.translatable("gui.arffornia.space_elevator.guide.wait"));
        }
        return missingGuidance("gui.arffornia.space_elevator.guide.get_items");
    }

    private Guidance buildGuidance() {
        if (!isBuilding()) {
            return Guidance.NONE;
        }
        if (!buildTab) {
            return new Guidance(List.of(tabBounds(buildTabX, buildTabW)), Component.translatable("gui.arffornia.space_elevator.guide.build_tab"));
        }
        if (this.menu.blockEntity.stillNeeded().isEmpty()) {
            return new Guidance(List.of(bounds(buildButton)), Component.translatable("gui.arffornia.space_elevator.guide.build"));
        }
        return missingGuidance("gui.arffornia.space_elevator.guide.gather");
    }

    /** The player's own stacks still to put in; when they hold none, the cards that are short. */
    private Guidance missingGuidance(String withoutItems) {
        List<Card> cards = shownCards() == null ? List.of() : shownCards();
        List<int[]> stacks = new ArrayList<>();
        for (Slot slot : this.menu.slots) {
            if (slot.container instanceof Inventory && cards.stream().anyMatch(card -> card.item() != null && !card.isDone() && slot.getItem().is(card.item()))) {
                stacks.add(new int[] {leftPos + slot.x - 1, topPos + slot.y - 1, ArfKit.SLOT + 1, ArfKit.SLOT + 1});
            }
        }
        if (!stacks.isEmpty()) {
            return new Guidance(stacks, Component.translatable("gui.arffornia.space_elevator.guide.put_in"));
        }
        List<int[]> missing = new ArrayList<>();
        for (int i = cardRows.first(); i < Math.min(cards.size(), cardRows.end()); i++) {
            if (!cards.get(i).isDone()) {
                missing.add(new int[] {leftPos + listArea().x(), topPos + cardRows.rowY(i), listArea().w(), shownRows.height() - 2});
            }
        }
        return new Guidance(missing, Component.translatable(withoutItems));
    }

    private boolean canLaunch() {
        return !this.isLaunchSent && this.menu.launchState().isReady();
    }

    @Nullable
    private Component launchReason(LaunchState.Kind kind) {
        return switch (kind) {
            case NOT_BUILT -> say("launch_closed", ElevatorPhases.name(ElevatorPhases.DELIVERY_PHASE));
            case AWAY, LOADING, MISSING -> say("launch_tooltip." + kind.name().toLowerCase(Locale.ROOT));
            case READY -> isBuilding() ? say("small_shot") : null;
            default -> null;
        };
    }

    private int[] tabBounds(int x, int w) {
        return new int[] {leftPos + x, topPos + tabY, w, ArfKit.TAB_H};
    }

    private static int[] bounds(ArfButton button) {
        return new int[] {button.getX(), button.getY(), button.getWidth(), button.getHeight()};
    }

    /** What the shown tab asks for, what lacks first, or null when it asks for nothing to put in. */
    @Nullable
    private List<Card> shownCards() {
        List<Card> cards = asked();
        return cards == null ? null : cards.stream().sorted(Comparator.comparing(Card::isDone)).toList();
    }

    @Nullable
    private List<Card> asked() {
        if (buildTab && this.menu.module() != null) {
            return this.menu.moduleWithStorage().parts().stream().map(part -> card(SpaceElevatorBlockEntity.requiredItem(part.item()), part.delivered(), part.count())).toList();
        }
        if (buildTab && !isBuilding() || !buildTab && !showsGoal()) {
            return null;
        }
        if (!this.menu.blockEntity.deliveriesOpen()) {
            return buildTab ? ElevatorPhases.cost(this.menu.blockEntity.phase() + 1).stream()
                    .map(cost -> card(cost.item(), this.menu.blockEntity.countItems(cost.item()), cost.count())).toList()
                    : this.menu.details().requirements().stream().map(asked -> card(SpaceElevatorBlockEntity.requiredItem(asked.itemId()), 0, asked.amount())).toList();
        }
        return this.menu.wants().stream().filter(want -> want.isGoal() != buildTab).map(want -> card(want.item(), want.given(), want.asked())).toList();
    }

    private static Card card(@Nullable Item item, int given, int asked) {
        return new Card(item, Math.min(given, asked), asked);
    }

    private static float share(@Nullable List<Card> cards) {
        return cards == null || cards.isEmpty() ? 0 : (float) cards.stream().mapToDouble(Card::share).average().orElse(0);
    }

    private static Component say(String key, Object... with) {
        return Component.translatable("gui.arffornia.space_elevator." + key, with);
    }

    /** Never 100 before the last item: rounding must not promise a launch. */
    private static int percent(float share) {
        return share >= 1 ? 100 : Math.min(99, (int) (share * 100));
    }

    private Status status(@Nullable List<Card> cards) {
        float share = share(cards);
        if (isChoosing()) {
            return new Status(say(sendsToModule() ? "status.no_goal" : "status.pick"), ArfTokens.TEXT_MUTED, 0);
        }
        if (buildTab) {
            if (cards == null) {
                return new Status(say("status.built"), ArfTokens.TEXT, 1);
            }
            return share >= 1 ? new Status(say(isBuilding() ? "status.build_ready" : "status.module_ready"), ArfTokens.TEXT, 1)
                    : new Status(say("status.added", percent(share)), ArfKit.GOLD, share);
        }
        LaunchState state = this.menu.launchState();
        return switch (state.kind()) {
            case NO_GOAL -> new Status(say("status.no_goal"), ArfTokens.TEXT_MUTED, 0);
            case NOT_BUILT -> new Status(say("status.not_built"), ArfKit.GOLD, 0);
            case AWAY -> new Status(say("launch.away", LaunchStrip.clock(state.secondsLeft())), ArfKit.GOLD, share);
            case MISSING -> new Status(say("status.loaded", percent(share)), ArfKit.GOLD, share);
            case LOADING -> new Status(say("launch.loading", LaunchStrip.clock(state.secondsLeft())), ArfKit.GOLD, 1 - state.secondsLeft() * 20F / RocketPad.LOADING_TICKS);
            case READY -> isBuilding() ? new Status(say("status.ready_small", this.menu.blockEntity.phase(), ElevatorPhases.LAST), ArfKit.GOLD, (float) this.menu.blockEntity.phase() / ElevatorPhases.LAST)
                    : new Status(say("status.ready"), ArfTokens.TEXT, 1);
        };
    }

    private Component chip() {
        if (buildTab) {
            return say(isBuilding() ? "chip.building" : "chip.built");
        }
        if (isBuilding() && !isChoosing() && this.menu.launchState().isReady()) {
            return say("chip.ready_small");
        }
        return say("chip." + (isChoosing() ? "no_goal" : this.menu.launchState().kind().name().toLowerCase(Locale.ROOT)));
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        MachineFrame.body(g, L.width(), L.bodyHeight(), L.header(), titleX(), titleWidth(), L.drawer());
        if (L.side() != null) {
            MachineFrame.card(g, L.side(), false);
        }
        MachineFrame.card(g, L.main(), false);
        MachineFrame.card(g, L.strip(), false);
        if (showsGoalCardOverTheSite()) {
            MachineFrame.card(g, L.view(), false);
        } else {
            MachineFrame.view(g, L.view());
            miniature.draw(g, this.menu.blockEntity, L.view(), partialTick);
        }
        ArfKit.slots(g, 0, 0, menu.slots);
        g.pose().popPose();
    }

    /** Without room for a goal card of its own, what a goal unlocks takes the site's place while the player chooses. */
    private boolean showsGoalCardOverTheSite() {
        return L.compact() && isChoosing() && !sendsToModule();
    }

    /** The world stays sharp behind the post, as beside any machine. */
    @Override
    protected void renderBlurredBackground(float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        sync();
        super.render(g, mouseX, mouseY, partialTick);
        int x = mouseX - leftPos, y = mouseY - topPos;
        ItemStack pointed = spots.stream().filter(spot -> spot.at().contains(x, y)).map(Spot::stack).findFirst().orElse(ItemStack.EMPTY);
        if (!pointed.isEmpty()) {
            g.renderTooltip(this.font, pointed, mouseX, mouseY);
        } else if (L.compact() && showsGoal() && x >= L.main().x() && x < changeBounds().x() && y >= L.main().y() && y < listed().listY()) {
            g.renderComponentTooltip(this.font, goalTooltip(), mouseX, mouseY);
        } else {
            this.renderTooltip(g, mouseX, mouseY);
        }
    }

    private List<Component> goalTooltip() {
        List<Component> lines = new ArrayList<>();
        lines.add(WebsiteText.of(this.menu.details().name()));
        List<ItemStack> items = unlocked();
        lines.add(items.isEmpty() ? say("no_unlocks") : say("unlocks"));
        items.stream().limit(TOOLTIP_UNLOCKS).map(ItemStack::getHoverName).forEach(lines::add);
        if (items.size() > TOOLTIP_UNLOCKS) {
            lines.add(say("more", items.size() - TOOLTIP_UNLOCKS));
        }
        return lines;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        spots.clear();
        List<Card> cards = shownCards();
        Status status = status(cards);
        if (titleWidth() > 0) {
            PixelText.text(g, say("title"), titleX(), (L.header() - 7) / 2 + 1, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        }
        chip(g, status);
        tab(g, goalTabX, goalTabW, goalTabLabel(), !buildTab, mouseX, mouseY);
        tab(g, buildTabX, buildTabW, buildTabLabel(), buildTab, mouseX, mouseY);
        PixelText.text(g, this.playerInventoryTitle, L.inventoryX(), L.inventoryLabelY(), ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        renderStatus(g, status);
        renderList(g, cards);
        if (showsGoalCardOverTheSite()) {
            renderGoalCard(g, L.view());
        } else if (L.side() != null && (buildTab || sendsToModule())) {
            renderSite(g, L.side());
        } else if (L.side() != null) {
            renderGoalCard(g, L.side());
        } else {
            unlocks.place(0, 0, 0, 1, 1, 0);
        }
    }

    private void tab(GuiGraphics g, int x, int w, Component label, boolean isShown, int mouseX, int mouseY) {
        int colour = ArfKit.tabPlate(g, x, tabY, w, label, isShown, isHovering(x, tabY, w, ArfKit.TAB_H, mouseX, mouseY));
        PixelText.centred(g, label, x, tabY, w, ArfKit.TAB_H - 1, colour);
    }

    /** The state beside the title, where the header has room for it; the strip says it at every size. */
    private void chip(GuiGraphics g, Status status) {
        Component text = chip();
        int x = titleX() + titleWidth() + 12, w = PixelText.width(text) + 20, h = 15, y = (L.header() - h) / 2 + 1;
        if (x + w > goalTabX - 8) {
            return;
        }
        ArfKit.framed(g, x, y, w, h, 2, 0, 2, 0, ArfTokens.BORDER, ArfTokens.SURFACE);
        GuiLint.box(g, "badge", x, y, w, h, ArfTokens.TEXT, ArfTokens.SURFACE, "", false);
        ArfKit.chamfer(g, x + 5, y + 5, 5, 5, 2.5F, 2.5F, 2.5F, 2.5F, status.colour());
        PixelText.centred(g, text, x + 7, y, w - 7, h, ArfTokens.TEXT);
    }

    private void renderStatus(GuiGraphics g, Status status) {
        Rect at = L.status();
        PixelText.text(g, status.text(), at.x(), at.y(), status.colour(), TutorialPaint.Align.LEFT);
        if (!isChoosing()) {
            bar(g, at.x(), at.y() + 12, at.w(), 4, status.share());
        }
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int h, float share) {
        g.fill(x, y, x + w, y + h, ArfTokens.PLUM_700);
        int inset = h > 3 ? 1 : 0, filled = Math.round((w - 2 * inset) * Math.min(1, share));
        if (inset > 0) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, ArfKit.WELL);
        }
        g.fill(x + inset, y + inset, x + inset + filled, y + h - inset, ArfTokens.ACCENT);
        BrandPaint.stripes(g, x + inset, y + inset, filled, h - 2 * inset);
        GuiLint.box(g, "progress", x, y, w, h, ArfTokens.PLUM_700, ArfTokens.SURFACE, "", false);
    }

    /** The list's title: what to do with it, or without a goal card the goal's own name. */
    private Component listTitle(@Nullable List<Card> cards) {
        if (isChoosing()) {
            return sendsToGoals() ? Component.translatable("hud.arffornia.target.module") : say(sendsToModule() ? "module_left" : isRefused ? "refused" : "choose");
        }
        if (buildTab) {
            return this.menu.module() != null ? say("module", this.menu.module().stage())
                    : !isBuilding() ? say("complete")
                    : say(share(cards) >= 1 ? "step_ready" : isFirstGoalDue() ? "step_later" : "step_add", ElevatorPhases.name(this.menu.blockEntity.phase() + 1));
        }
        if (cards == null) {
            return say(this.laidOut.kind() == ElevatorGoal.Kind.TOUR ? "tour" : "unavailable");
        }
        return L.compact() ? WebsiteText.of(this.menu.details().name()) : say(share(cards) >= 1 ? "all_loaded" : this.menu.launchState().kind() == LaunchState.Kind.AWAY ? "tab.next_goal" : "to_load");
    }

    private void renderList(GuiGraphics g, @Nullable List<Card> cards) {
        Rect list = listArea();
        int titleW = L.compact() && changeButton.visible ? changeBounds().x() - 4 - list.x() : list.w();
        PixelText.text(g, PixelText.fit(listTitle(cards), titleW), list.x(), listed().main().y() + 5, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
        ModuleWord module = buildTab ? ModuleWord.NONE : moduleWord(this.menu.module());
        if (module == ModuleWord.NOW && !sendsToModule()) {
            PixelText.lines(g, moduleLines(), list.x(), L.main().y() + 5, ArfKit.GOLD);
        }
        if (isChoosing()) {
            if (!sendsToModule()) {
                nextRows.renderBar(g);
            }
            if (sendsToModule()) {
                words(g, sendsToGoals() ? moduleLine() : say("module_left_body"), list.y());
            } else if (this.laidOut.next().isEmpty()) {
                words(g, say(WebProgression.isAvailable() ? "choose_body" : "choose_body_no_graph"), list.y());
            } else if (module == ModuleWord.ANY_TIME && (nextRows.end() - nextRows.first()) * GOAL_ROW + moduleLines().size() * PixelText.LINE + 2 <= listed().listRoom()) {
                PixelText.lines(g, moduleLines(), list.x(), list.y() + (nextRows.end() - nextRows.first()) * GOAL_ROW + 2, ArfTokens.TEXT);
            }
        } else if (cards == null) {
            words(g, say(buildTab ? "complete_body" : this.laidOut.kind() == ElevatorGoal.Kind.TOUR ? "tour_body" : "unavailable_body"), list.y());
        } else {
            List<FormattedText> note = new ArrayList<>(note().map(text -> PixelText.wrap(text, list.w(), 5)).orElse(List.of()));
            if (module == ModuleWord.ANY_TIME) {
                note.addAll(moduleLines());
            }
            shownRows = listed().rows(cards.size(), note.isEmpty() ? 0 : note.size() * PixelText.LINE + 2,
                    cards.stream().allMatch(card -> PixelText.width(card.name()) <= nameWidth(card, list.w() - ScrollList.BAR_W - 3)));
            cardRows.place(list.x(), list.y(), list.w(), shownRows.visible(), shownRows.height(), cards.size());
            for (int i = cardRows.first(); i < cardRows.end(); i++) {
                renderRow(g, cards.get(i), list.x(), cardRows.rowY(i), list.w() - (cardRows.scrolls() ? ScrollList.BAR_W + 3 : 0));
            }
            cardRows.renderBar(g);
            int under = list.y() + shownRows.visible() * shownRows.height();
            if (cardRows.end() < cards.size()) {
                PixelText.text(g, say("more_below", cards.size() - cardRows.end()), list.x() + 20, under + 1, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
            } else if (shownRows.hasNote()) {
                PixelText.lines(g, note, list.x(), under + 2, buildTab ? ArfKit.GOLD : module == ModuleWord.ANY_TIME ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED);
            }
            if (L.compact() && this.menu.module() != null && buildTab && cards.size() == 1 && moduleBlock().isEmpty()) {
                words(g, moduleState(), list.y() + ConsoleLayout.ROW + 3);
            }
        }
    }

    /** Under the items: on the build tab, what comes before them; on the goal's, why no big rocket leaves yet, or that the wait is the crane at work. */
    private Optional<Component> note() {
        if (buildTab) {
            return isFirstGoalDue() ? Optional.of(say("first_goal")) : moduleBlock();
        }
        return isBuilding() && this.menu.blockEntity.deliveriesOpen() ? Optional.of(say("small_shot"))
                : this.menu.launchState().kind() == LaunchState.Kind.LOADING ? Optional.of(say("crane_loads")) : Optional.empty();
    }

    private void words(GuiGraphics g, Component text, int y) {
        PixelText.lines(g, PixelText.wrap(text, listArea().w(), 7), listArea().x(), y, ArfTokens.TEXT);
    }

    private static Component count(Card card) {
        return Component.translatable("gui.arffornia.progress_count", card.given(), card.asked());
    }

    private static int nameWidth(Card card, int rowWidth) {
        return rowWidth - 20 - PixelText.width(count(card)) - 6;
    }

    private void renderRow(GuiGraphics g, Card card, int x, int y, int w) {
        Component count = count(card);
        int textX = x + 20;
        if (card.item() != null) {
            ItemStack stack = new ItemStack(card.item());
            g.renderItem(stack, x, y);
            spots.add(new Spot(new Rect(x, y, w, shownRows.height() - 1), stack));
        }
        if (shownRows.isDense()) {
            PixelText.text(g, card.name(), textX, y + 4, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            PixelText.text(g, count, x + w, y + 4, card.isDone() ? ArfTokens.TEXT_MUTED : ArfKit.GOLD, TutorialPaint.Align.RIGHT);
            return;
        }
        List<FormattedText> name = PixelText.wrap(card.name(), nameWidth(card, w), 2);
        PixelText.lines(g, name, textX, y + (name.size() == 1 ? 5 : 0), ArfTokens.TEXT);
        PixelText.text(g, count, x + w, y + 5, card.isDone() ? ArfTokens.TEXT_MUTED : ArfKit.GOLD, TutorialPaint.Align.RIGHT);
        bar(g, textX, y + 18, w - 20, 2, card.share());
    }

    /** What the goal card lists: the items of the goal, or of the one picked in the list. */
    private List<ItemStack> unlocked() {
        List<String> ids = isChoosing() ? picked == null ? List.of() : picked.unlocks()
                : this.menu.details() == null || this.menu.details().unlocks() == null ? List.of()
                : this.menu.details().unlocks().stream().map(ArfforniaApiDtos.MilestoneUnlock::itemId).toList();
        return ids.stream().map(SpaceElevatorBlockEntity::requiredItem).filter(item -> item != null).map(ItemStack::new).toList();
    }

    private List<ItemStack> askedByPicked() {
        return picked == null ? List.of() : picked.deliver().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .filter(asked -> SpaceElevatorBlockEntity.requiredItem(asked.getKey()) != null)
                .map(asked -> new ItemStack(SpaceElevatorBlockEntity.requiredItem(asked.getKey()), Math.max(1, asked.getValue()))).limit(MAX_ASKED).toList();
    }

    /** The goal's name and what it unlocks; while the player chooses, what the picked one asks for and unlocks. */
    private void renderGoalCard(GuiGraphics g, Rect card) {
        int x = card.x() + INSET, w = card.w() - 2 * INSET, y = card.y() + 5;
        if (isUnderSidebar() && leftPos + x < ArfKit.SIDEBAR_W) {
            y = Math.max(y, ArfKit.SIDEBAR_H + 4 - topPos);
        }
        if (isChoosing()) {
            List<ItemStack> asked = askedByPicked();
            if (!asked.isEmpty()) {
                PixelText.text(g, say("requirements"), x, y, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
                y += 11 + renderAsked(g, asked, x, y + 11, w / ASKED_W) + 4;
            }
        } else {
            ArfforniaApiDtos.MilestoneDetails details = this.menu.details();
            PixelText.text(g, goalTabLabel(), x, y, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
            if (details != null && details.stageNumber() != null) {
                PixelText.text(g, say("stage", details.stageNumber()), x + w, y, ArfTokens.TEXT, TutorialPaint.Align.RIGHT);
            }
            PixelText.lines(g, goalNameLines(), x, y + 12, ArfTokens.ACCENT_TEXT);
            y = changeBounds().y() + (changeButton.visible ? changeBounds().h() + 7 : 5);
        }
        if (y + 11 + SLOT_GRID > card.bottom()) {
            unlocks.place(x, y, w, 1, SLOT_GRID, 0);
            return;
        }
        List<ItemStack> items = unlocked();
        PixelText.text(g, say("unlocks"), x, y, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        y += 11;
        if (items.isEmpty()) {
            unlocks.place(x, y, w, 1, SLOT_GRID, 0);
            PixelText.lines(g, PixelText.wrap(say(picked == null && this.menu.details() == null ? "no_goal_unlocks" : "no_unlocks"), w, 6), x, y, ArfTokens.TEXT);
            return;
        }
        int columns = w / SLOT_GRID, rows = Math.max(1, (card.bottom() - 4 - y) / SLOT_GRID);
        unlocks.place(x, y, w, rows, SLOT_GRID, Math.ceilDiv(items.size(), columns));
        grid(g, items, unlocks.first() * columns, Math.min(items.size(), unlocks.end() * columns), x, y, columns);
        unlocks.renderBar(g);
    }

    /** The number stands beside its icon: three digits over a slot would run into the next one. Returns the height taken. */
    private int renderAsked(GuiGraphics g, List<ItemStack> asked, int x, int y, int columns) {
        for (int i = 0; i < asked.size(); i++) {
            int left = x + i % columns * ASKED_W, top = y + i / columns * ASKED_H;
            g.renderItem(asked.get(i), left, top);
            PixelText.text(g, say("asked_count", asked.get(i).getCount()), left + 18, top + 5, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            spots.add(new Spot(new Rect(left, top, ASKED_W - 2, ASKED_H - 1), asked.get(i).copyWithCount(1)));
        }
        return Math.ceilDiv(asked.size(), columns) * ASKED_H;
    }

    /** Items {@code from} to {@code end} in slots, {@code columns} to a row. Returns the height they take. */
    private int grid(GuiGraphics g, List<ItemStack> items, int from, int end, int x, int y, int columns) {
        for (int i = from; i < end; i++) {
            int left = x + 1 + (i - from) % columns * SLOT_GRID, top = y + 1 + (i - from) / columns * SLOT_GRID;
            ArfKit.slot(g, left, top);
            g.renderItem(items.get(i), left, top);
            g.renderItemDecorations(this.font, items.get(i), left, top);
            spots.add(new Spot(new Rect(left, top, SLOT_GRID - 1, SLOT_GRID - 1), items.get(i).copyWithCount(1)));
        }
        return Math.ceilDiv(end - from, columns) * SLOT_GRID + 1;
    }

    /** Why no part of the module can be made yet: the goal that unlocks its machine, and what that machine runs on. */
    private Optional<Component> moduleBlock() {
        return this.menu.module() == null || this.menu.goalBeforeModule() == null ? Optional.empty()
                : Optional.of(say("module_goal_before", WebsiteText.of(this.menu.goalBeforeModule())));
    }

    private Component moduleState() {
        return say(canDeliver() ? "module_opens" : this.menu.module().milestonesMissing() > 0 ? "module_done" : "module_complete");
    }

    /** Beside the build, its three steps and what the next one opens; beside the module, how far the stage is. The goal stays named under them. */
    private void renderSite(GuiGraphics g, Rect card) {
        int x = card.x() + INSET, w = card.w() - 2 * INSET, y = card.y() + 5;
        unlocks.place(x, y, w, 1, SLOT_GRID, 0);
        StageModule module = this.menu.module();
        if (module != null) {
            int done = Math.min(module.done(), module.milestonesNeeded());
            PixelText.lines(g, PixelText.wrap(say("milestones"), w - 30, 2), x, y, ArfTokens.TEXT_MUTED);
            PixelText.text(g, Component.translatable("gui.arffornia.progress_count", done, module.milestonesNeeded()), x + w, y, ArfTokens.TEXT, TutorialPaint.Align.RIGHT);
            bar(g, x, y + 21, w, 4, module.milestonesNeeded() == 0 ? 1 : done / (float) module.milestonesNeeded());
            PixelText.lines(g, PixelText.wrap(moduleState(), w, 6), x, y + 31, ArfTokens.TEXT);
        } else {
            PixelText.text(g, say("steps"), x, y, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
            y += 14;
            int built = this.menu.blockEntity.phase();
            for (int step = 1; step <= ElevatorPhases.LAST; step++) {
                boolean isBuilt = step <= built, isNext = step == built + 1;
                int colour = isNext ? ArfTokens.ACCENT_TEXT : isBuilt ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED;
                if (isBuilt) {
                    ArfKit.check(g, x + 3, y + 4, 7, ArfTokens.TEXT_MUTED);
                } else {
                    PixelText.text(g, say("stage_number", step), x, y, colour, TutorialPaint.Align.LEFT);
                }
                y += PixelText.lines(g, PixelText.wrap(ElevatorPhases.name(step), w - 11, 2), x + 11, y, colour) + 2;
                if (isNext) {
                    y += PixelText.lines(g, PixelText.wrap(say("opens." + step), w - 11, 3), x + 11, y, ArfTokens.TEXT) + 2;
                }
                y += 3;
            }
        }
        if (this.menu.details() != null) {
            List<FormattedText> name = goalNameLines();
            int top = card.bottom() - 5 - name.size() * PixelText.LINE;
            PixelText.text(g, goalTabLabel(), x, top - 11, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
            PixelText.lines(g, name, x, top, ArfTokens.TEXT);
        }
    }
}
