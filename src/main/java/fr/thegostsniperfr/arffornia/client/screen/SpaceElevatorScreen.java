package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost;
import fr.thegostsniperfr.arffornia.client.web.ProgressionWebSession;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.network.ServerboundBuildElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundDeliverModulePacket;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.LaunchState;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.client.rocket.LaunchStrip;
import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The launch post. On the left, everything the goal unlocks. On the right two tabs over the player's inventory: the goal,
 * with what each quay still waits for and Launch, and the site, with what the next build step waits for and Build (once
 * built, the Noyau module). Choosing a goal shows what it unlocks and asks for before anything is decided. Two kit panels
 * sized to the 320x240 GUI canvas; the slots are where {@link SpaceElevatorMenu} puts them.
 */
public class SpaceElevatorScreen extends AbstractContainerScreen<SpaceElevatorMenu> implements TutorialWidgetHost {
    private static final int LEFT_W = 140, SIDE_W = 176, PAD = 8, INNER_W = SIDE_W - 2 * PAD, SIDE = SpaceElevatorMenu.SIDE_X + PAD;
    private static final int TAB_Y = 3, NAME_Y = 22;
    private static final int CARDS_Y = 40, CARD_W = 154, CARD_H = 24, CARD_ROW = 26, CARD_ROWS = 2;
    /** More things than cards fit, or a name too long for its card, are lines; one more than fits under the title takes its place. */
    private static final int LINE_H = 17, LINE_ROW = 18, LINE_ROWS = 3, LINE_LEADING = 9;
    private static final int NEXT_Y = 36, NEXT_ROW = 19, NEXT_ROWS = 3;
    private static final int BUTTON_Y = 94, BUTTON_H = 16, HALF_W = 78;
    private static final int LIST_Y = 21, LIST_BOTTOM = 202, GRID_COLUMNS = 6, NAMED_ROW = 18, NAMED_MAX = 9;
    private static final int ASKS_PER_ROW = 3, ASKS_PITCH = 41, ASKS_NAMED = 3, SURPLUS_H = 20;

    /** One thing asked for; {@code place} says where it goes, or null while there is no quay. */
    private record Card(@Nullable Item item, int given, int asked, @Nullable Component place) {
        Component name() {
            return item == null ? Component.empty() : item.getDescription();
        }
    }

    private final ScrollList unlocks = new ScrollList(), cardRows = new ScrollList(), nextRows = new ScrollList();
    private final List<NextGoalButton> nextGoals = new ArrayList<>();
    private ArfButton launchButton, buildButton, deliverButton, depositButton, changeButton, chooseButton, otherButton, surplusButton;
    private int laidOutStage;
    private boolean isLaunchSent;
    private ElevatorGoal laidOut;
    @Nullable
    private ElevatorGoal.Next picked;
    private boolean isChanging;
    private boolean isRefused;
    private boolean buildTab;
    /** What the Launch button's tooltip is about. */
    @Nullable
    private LaunchState.Kind explained;
    private boolean laidOutAway;
    private int goalTabX, goalTabW, buildTabX, buildTabW;

    public SpaceElevatorScreen(SpaceElevatorMenu pMenu, Inventory pPlayerInventory, Component pTitle) {
        super(pMenu, pPlayerInventory, pTitle);
        this.imageWidth = SpaceElevatorMenu.SIDE_X + SIDE_W;
        this.imageHeight = 208;
        this.inventoryLabelX = SIDE;
        this.inventoryLabelY = SpaceElevatorMenu.PLAYER_INVENTORY_Y - 12;
        this.buildTab = pMenu.blockEntity.phase() < ElevatorPhases.LAST;
    }

    @Override
    protected void init() {
        super.init();
        this.topPos = ArfKit.clearOfSidebar(this.leftPos, this.topPos, this.imageHeight, this.height);
        this.laidOut = this.menu.goal();
        // The buttons are made again, without their tooltips.
        this.explained = null;
        this.laidOutAway = isRocketAway();
        int left = SIDE, right = SIDE + INNER_W - HALF_W;
        this.launchButton = button(left, "launch", ArfKit.Variant.PRIMARY, () -> {
            PacketDistributor.sendToServer(new ServerboundLaunchElevatorPacket(this.menu.blockEntity.getBlockPos()));
            this.isLaunchSent = true;
            if (!TutorialSandbox.isSandboxId(this.menu.blockEntity.getLinkedProgressionId())) {
                RocketClient.watchNextLaunch();
                onClose();
            }
        });
        this.buildButton = button(left, "build", ArfKit.Variant.PRIMARY,
                () -> PacketDistributor.sendToServer(new ServerboundBuildElevatorPacket(this.menu.blockEntity.getBlockPos())));
        this.deliverButton = button(left, "deliver", ArfKit.Variant.PRIMARY,
                () -> PacketDistributor.sendToServer(new ServerboundDeliverModulePacket(this.menu.blockEntity.getBlockPos())));
        this.deliverButton.setTooltip(Tooltip.create(Component.translatable("gui.arffornia.space_elevator.deliver_tooltip")));
        this.depositButton = button(right, "deposit", ArfKit.Variant.SECONDARY, () -> press(SpaceElevatorMenu.DEPOSIT_ALL));
        this.depositButton.setTooltip(Tooltip.create(Component.translatable("gui.arffornia.space_elevator.deposit_tooltip")));
        this.chooseButton = button(left, "target", ArfKit.Variant.PRIMARY, this::choose);
        this.otherButton = button(right, isChanging ? "keep" : "open_graph", ArfKit.Variant.SECONDARY, this::keepOrOpenGraph);
        Component change = Component.translatable("gui.arffornia.space_elevator.change");
        int changeW = ArfKit.buttonWidth(change);
        this.changeButton = addRenderableWidget(new ArfButton(leftPos + SIDE + INNER_W - changeW, topPos + NAME_Y - 2, changeW, 15, change, ArfKit.Variant.SECONDARY,
                pressed -> change(true)));
        this.surplusButton = addRenderableWidget(new ArfButton(leftPos + PAD, topPos + LIST_BOTTOM - 16, LEFT_W - 2 * PAD, 16,
                Component.translatable("gui.arffornia.space_elevator.take_back"), ArfKit.Variant.SECONDARY, pressed -> press(SpaceElevatorMenu.TAKE_BACK)));
        this.surplusButton.setTooltip(Tooltip.create(Component.translatable("gui.arffornia.space_elevator.take_back_tooltip")));
        this.laidOutStage = moduleStage();
        this.nextGoals.clear();
        List<ElevatorGoal.Next> next = this.laidOut.next();
        if (picked == null || next.stream().noneMatch(goal -> goal.key().equals(picked.key()))) {
            picked = next.isEmpty() ? null : next.getFirst();
        }
        int rowW = INNER_W - (next.size() > NEXT_ROWS ? ScrollList.BAR_W + 3 : 0);
        next.forEach(goal -> this.nextGoals.add(addRenderableWidget(new NextGoalButton(leftPos + SIDE, topPos + NEXT_Y, rowW, goal, this::pick))));
        this.nextRows.place(SIDE, NEXT_Y, INNER_W, NEXT_ROWS, NEXT_ROW, next.size());
        this.goalTabX = SIDE;
        this.goalTabW = ArfKit.tabWidth(goalTabLabel());
        this.buildTabX = this.goalTabX + this.goalTabW;
        this.buildTabW = ArfKit.tabWidth(buildTabLabel());
        sync();
    }

    private ArfButton button(int x, String key, ArfKit.Variant variant, Runnable action) {
        return addRenderableWidget(new ArfButton(leftPos + x, topPos + BUTTON_Y, HALF_W, BUTTON_H, Component.translatable("gui.arffornia.space_elevator." + key),
                variant, pressed -> action.run()));
    }

    private void press(int id) {
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
    }

    private void keepOrOpenGraph() {
        if (isChanging) {
            change(false);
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
        return Component.translatable("gui.arffornia.space_elevator.tab." + (this.laidOutAway ? "next_goal" : "goal"));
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

    private boolean isBuilding() {
        return this.menu.blockEntity.phase() < ElevatorPhases.LAST;
    }

    /** The goal tab lists goals to choose from: the team has none, or wants another. */
    private boolean isChoosing() {
        return !buildTab && (isChanging || this.laidOut.kind() == ElevatorGoal.Kind.CHOOSE);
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
        LaunchState launch = this.menu.launchState();
        this.launchButton.visible = showsGoal();
        this.launchButton.active = canLaunch();
        this.launchButton.setMessage(launchLabel(launch));
        if (this.explained != launch.kind()) {
            this.explained = launch.kind();
            Component reason = launchReason(launch.kind());
            this.launchButton.setTooltip(reason == null ? null : Tooltip.create(reason));
        }
        this.buildButton.visible = buildTab && isBuilding();
        this.buildButton.active = this.menu.blockEntity.stillNeeded().isEmpty();
        this.deliverButton.visible = buildTab && canDeliver();
        this.depositButton.visible = this.launchButton.visible || this.buildButton.visible;
        this.depositButton.active = holdsWanted();
        this.changeButton.visible = !buildTab && !isChanging && this.laidOut.kind() != ElevatorGoal.Kind.CHOOSE && !this.laidOut.next().isEmpty();
        this.chooseButton.visible = choosing && picked != null;
        this.otherButton.visible = choosing && (isChanging || WebProgression.isAvailable());
        this.surplusButton.visible = this.menu.hasSurplus();
        for (int i = 0; i < nextGoals.size(); i++) {
            NextGoalButton row = nextGoals.get(i);
            int y = nextRows.rowY(i);
            row.visible = choosing && y >= 0;
            row.isPicked = picked != null && picked.equals(this.laidOut.next().get(i));
            row.setY(topPos + y);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!this.menu.goal().equals(this.laidOut)) {
            this.isLaunchSent = false;
            this.isRefused = false;
            this.isChanging = false;
            this.unlocks.scrollTo(0);
            this.cardRows.scrollTo(0);
            rebuildWidgets();
        } else if (moduleStage() != this.laidOutStage || isRocketAway() != this.laidOutAway) {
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
            if (y >= TAB_Y && y < TAB_Y + ArfKit.TAB_H && x >= goalTabX && x < buildTabX + buildTabW) {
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
            if (slot.container instanceof Inventory && cards.stream().anyMatch(card -> card.item() != null && card.given() < card.asked() && slot.getItem().is(card.item()))) {
                stacks.add(new int[] {leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18});
            }
        }
        if (!stacks.isEmpty()) {
            return new Guidance(stacks, Component.translatable("gui.arffornia.space_elevator.guide.put_in"));
        }
        List<int[]> missing = new ArrayList<>();
        for (int i = cardRows.first(); i < Math.min(cards.size(), cardRows.end()); i++) {
            if (cards.get(i).given() < cards.get(i).asked()) {
                missing.add(new int[] {leftPos + SIDE, topPos + cardRows.rowY(i), CARD_W, areLines(cards) ? LINE_H : CARD_H});
            }
        }
        return new Guidance(missing, Component.translatable(withoutItems));
    }

    private boolean canLaunch() {
        return !this.isLaunchSent && this.menu.launchState().isReady();
    }

    private boolean isRocketAway() {
        return this.menu.launchState().kind() == LaunchState.Kind.AWAY;
    }

    private static Component launchLabel(LaunchState state) {
        String key = "gui.arffornia.space_elevator.launch";
        return switch (state.kind()) {
            case AWAY -> Component.translatable(key + ".away", LaunchStrip.clock(state.secondsLeft()));
            case LOADING -> Component.translatable(key + ".loading", LaunchStrip.clock(state.secondsLeft()));
            default -> Component.translatable(key);
        };
    }

    @Nullable
    private static Component launchReason(LaunchState.Kind kind) {
        return switch (kind) {
            case NOT_BUILT -> Component.translatable("gui.arffornia.space_elevator.launch_closed", ElevatorPhases.name(ElevatorPhases.DELIVERY_PHASE));
            case AWAY, LOADING, MISSING -> Component.translatable("gui.arffornia.space_elevator.launch_tooltip." + kind.name().toLowerCase(Locale.ROOT));
            default -> null;
        };
    }

    private int[] tabBounds(int x, int w) {
        return new int[] {leftPos + x, topPos + TAB_Y, w, ArfKit.TAB_H};
    }

    private static int[] bounds(ArfButton button) {
        return new int[] {button.getX(), button.getY(), button.getWidth(), button.getHeight()};
    }

    /** What the shown tab asks for, or null when it asks for nothing to put in. */
    @Nullable
    private List<Card> shownCards() {
        if (buildTab && this.menu.module() != null) {
            return this.menu.moduleWithStorage().parts().stream().sorted(Comparator.comparing(part -> part.missing() == 0))
                    .map(part -> named(SpaceElevatorBlockEntity.requiredItem(part.item()), part.delivered(), part.count())).toList();
        }
        if (buildTab && !isBuilding() || !buildTab && !showsGoal()) {
            return null;
        }
        if (!this.menu.blockEntity.deliveriesOpen()) {
            return buildTab ? ElevatorPhases.cost(this.menu.blockEntity.phase() + 1).stream()
                    .map(cost -> named(cost.item(), this.menu.blockEntity.countItems(cost.item()), cost.count())).toList()
                    : this.menu.details().requirements().stream().map(asked -> named(SpaceElevatorBlockEntity.requiredItem(asked.itemId()), 0, asked.amount())).toList();
        }
        List<Want> wants = this.menu.wants();
        int stands = RocketSite.level(this.menu.blockEntity.level()).stands().size();
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < wants.size(); i++) {
            Want want = wants.get(i);
            if (want.isGoal() != buildTab) {
                cards.add(new Card(want.item(), want.given(), want.asked(), Component.translatable("gui.arffornia.space_elevator.quay", i % stands + 1)));
            }
        }
        return cards;
    }

    private static Card named(@Nullable Item item, int given, int asked) {
        return new Card(item, Math.min(given, asked), asked, null);
    }

    private static boolean areLines(List<Card> cards) {
        return cards.size() > CARD_ROWS || cards.stream().anyMatch(card -> ArfKit.width(card.name(), ArfKit.Font.LABEL, ArfKit.CAPTION) > CARD_W - 22 - 4 - 9);
    }

    /** The left panel already names the build step, so its last line need not hide behind a scroll bar. */
    private boolean linesTakeTheTitle(@Nullable List<Card> cards) {
        return buildTab && isBuilding() && cards != null && cards.size() == LINE_ROWS + 1;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        ArfKit.panel(g, leftPos, topPos, LEFT_W, imageHeight);
        ArfKit.panel(g, leftPos + SpaceElevatorMenu.SIDE_X, topPos, SIDE_W, imageHeight);
        ArfKit.slots(g, leftPos, topPos, menu.slots);
    }

    /** The world stays sharp behind the post, as beside any machine. */
    @Override
    protected void renderBlurredBackground(float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        sync();
        super.render(g, mouseX, mouseY, partialTick);
        ItemStack pointed = pointedAt(mouseX - leftPos, mouseY - topPos);
        if (pointed.isEmpty()) {
            this.renderTooltip(g, mouseX, mouseY);
        } else {
            g.renderTooltip(this.font, pointed, mouseX, mouseY);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        ArfKit.label(g, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, INNER_W);
        ArfKit.tabRule(g, SIDE, TAB_Y, INNER_W);
        ArfKit.tab(g, goalTabX, TAB_Y, goalTabW, goalTabLabel(), !buildTab, isHovering(goalTabX, TAB_Y, goalTabW, ArfKit.TAB_H, mouseX, mouseY));
        ArfKit.tab(g, buildTabX, TAB_Y, buildTabW, buildTabLabel(), buildTab, isHovering(buildTabX, TAB_Y, buildTabW, ArfKit.TAB_H, mouseX, mouseY));
        renderTab(g);
        if (buildTab) {
            renderSite(g);
        } else {
            renderUnlocks(g);
        }
    }

    private void title(GuiGraphics g, Component text, int width) {
        Optional<Float> size = Stream.of(ArfKit.TITLE, ArfKit.BODY).filter(fits -> ArfKit.width(text, ArfKit.Font.DISPLAY, fits) <= width).findFirst();
        if (size.isPresent()) {
            ArfKit.text(g, text, ArfKit.Font.DISPLAY, size.get(), SIDE, NAME_Y + (ArfKit.TITLE - size.get()) / 2, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
        } else {
            ArfKit.lines(g, ArfKit.wrap(text, ArfKit.Font.STRONG, ArfKit.CAPTION, width, 2), ArfKit.CAPTION, 9, SIDE, NAME_Y - 1, ArfTokens.ACCENT_TEXT);
        }
    }

    private void words(GuiGraphics g, Component text, int y, int maxLines) {
        ArfKit.lines(g, ArfKit.wrap(text, ArfKit.Font.BODY, ArfKit.CAPTION, INNER_W, maxLines), ArfKit.CAPTION, 12, SIDE, y, ArfTokens.TEXT);
    }

    private void renderTab(GuiGraphics g) {
        ArfforniaApiDtos.MilestoneDetails details = this.menu.details();
        if (!buildTab && details != null && details.stageNumber() != null) {
            Component stage = Component.translatable("gui.arffornia.space_elevator.stage", details.stageNumber());
            int badgeX = SIDE + INNER_W - ArfKit.badgeWidth(stage);
            if (badgeX >= buildTabX + buildTabW + 4) {
                ArfKit.badge(g, stage, badgeX, TAB_Y + 2, ArfTokens.SECOND);
            }
        }
        List<Card> cards = shownCards();
        if (isChoosing()) {
            title(g, Component.translatable("gui.arffornia.space_elevator." + (isRefused ? "refused" : "choose")), INNER_W);
            if (this.laidOut.next().isEmpty()) {
                words(g, Component.translatable("gui.arffornia.space_elevator." + (WebProgression.isAvailable() ? "choose_body" : "choose_body_no_graph")), CARDS_Y, 4);
            }
            nextRows.renderBar(g);
        } else if (buildTab) {
            int next = this.menu.blockEntity.phase() + 1;
            if (!linesTakeTheTitle(cards)) {
                title(g, this.menu.module() != null ? Component.translatable("gui.arffornia.space_elevator.module", this.menu.module().stage())
                        : isBuilding() ? Component.translatable("gui.arffornia.space_elevator.phase_title", ElevatorPhases.name(next), next, ElevatorPhases.LAST)
                        : Component.translatable("gui.arffornia.space_elevator.complete"), INNER_W);
            }
            if (cards == null) {
                words(g, Component.translatable("gui.arffornia.space_elevator.complete_body"), CARDS_Y, 4);
            }
        } else if (details != null) {
            title(g, WebsiteText.of(details.name()), changeButton.visible ? INNER_W - changeButton.getWidth() - 4 : INNER_W);
        } else {
            String key = "gui.arffornia.space_elevator." + (this.laidOut.kind() == ElevatorGoal.Kind.TOUR ? "tour" : "unavailable");
            title(g, Component.translatable(key), changeButton.visible ? INNER_W - changeButton.getWidth() - 4 : INNER_W);
            words(g, Component.translatable(key + "_body"), CARDS_Y, 4);
        }
        if (cards != null) {
            boolean isWhole = linesTakeTheTitle(cards), areLines = areLines(cards);
            cardRows.place(SIDE, isWhole ? NAME_Y : CARDS_Y, INNER_W, isWhole ? LINE_ROWS + 1 : areLines ? LINE_ROWS : CARD_ROWS, areLines ? LINE_ROW : CARD_ROW, cards.size());
            for (int i = cardRows.first(); i < cardRows.end(); i++) {
                if (areLines) {
                    renderLine(g, cards.get(i), cardRows.rowY(i));
                } else {
                    renderCard(g, cards.get(i), cardRows.rowY(i));
                }
            }
            cardRows.renderBar(g);
        }
    }

    private static Component count(Card card) {
        return Component.translatable("gui.arffornia.progress_count", card.given(), card.asked());
    }

    private void renderLine(GuiGraphics g, Card card, int y) {
        int width = cardRows.scrolls() ? CARD_W : INNER_W;
        float countW = ArfKit.width(count(card), ArfKit.Font.LABEL, ArfKit.CAPTION);
        if (card.item() != null) {
            g.renderItem(new ItemStack(card.item()), SIDE, y);
        }
        List<FormattedText> name = ArfKit.wrap(card.name(), ArfKit.Font.BODY, ArfKit.CAPTION, width - 20 - 4 - countW, 2);
        ArfKit.lines(g, name, ArfKit.CAPTION, LINE_LEADING, SIDE + 20, y + (LINE_ROW - name.size() * LINE_LEADING) / 2, ArfTokens.TEXT);
        ArfKit.centredText(g, count(card), ArfKit.Font.LABEL, ArfKit.CAPTION, SIDE + width, y, LINE_H, card.given() >= card.asked() ? ArfTokens.SECOND_TEXT : ArfTokens.TEXT,
                TutorialPaint.Align.RIGHT);
    }

    private void renderCard(GuiGraphics g, Card card, int y) {
        boolean isDone = card.given() >= card.asked();
        ArfKit.framed(g, SIDE, y, CARD_W, CARD_H, ArfKit.CUT, 0, ArfKit.CUT, 0, ArfTokens.BORDER, ArfTokens.SURFACE_RAISED);
        if (card.item() != null) {
            g.renderItem(new ItemStack(card.item()), SIDE + 3, y + 4);
        }
        int textX = SIDE + 22, room = CARD_W - 22 - 4;
        ArfKit.text(g, ArfKit.fit(card.name(), ArfKit.Font.LABEL, ArfKit.CAPTION, isDone ? room - 9 : room), ArfKit.Font.LABEL, ArfKit.CAPTION, textX, y + 1, ArfTokens.TEXT,
                TutorialPaint.Align.LEFT);
        ArfKit.text(g, count(card), ArfKit.Font.LABEL, ArfKit.CAPTION, textX, y + 10, isDone ? ArfTokens.SECOND_TEXT : ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        if (card.place() != null) {
            ArfKit.text(g, card.place(), ArfKit.Font.LABEL, ArfKit.CAPTION, textX + room, y + 10, ArfTokens.TEXT_MUTED, TutorialPaint.Align.RIGHT);
        }
        BrandPaint.bar(g, textX, y + 20, room, 2, card.asked() == 0 ? 1 : card.given() / (float) card.asked(), isDone);
        if (isDone) {
            ArfKit.check(g, SIDE + CARD_W - 8, y + 6, 7, ArfTokens.SECOND_TEXT);
        }
    }

    /** What the left panel lists: the items of the goal, or of the one picked in the list. */
    private List<ItemStack> unlocked() {
        List<String> ids = isChoosing() ? picked == null ? List.of() : picked.unlocks()
                : this.menu.details() == null || this.menu.details().unlocks() == null ? List.of()
                : this.menu.details().unlocks().stream().map(ArfforniaApiDtos.MilestoneUnlock::itemId).toList();
        return ids.stream().map(SpaceElevatorBlockEntity::requiredItem).filter(item -> item != null).map(ItemStack::new).toList();
    }

    private List<ItemStack> askedByPicked() {
        return !isChoosing() || picked == null ? List.of() : picked.deliver().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .filter(asked -> SpaceElevatorBlockEntity.requiredItem(asked.getKey()) != null)
                .map(asked -> new ItemStack(SpaceElevatorBlockEntity.requiredItem(asked.getKey()), Math.max(1, asked.getValue()))).limit(2 * ASKS_PER_ROW).toList();
    }

    private static int asksPerRow(List<ItemStack> asked) {
        return asked.size() <= ASKS_NAMED ? 1 : ASKS_PER_ROW;
    }

    private static int asksHeight(List<ItemStack> asked) {
        return asked.isEmpty() ? 0 : 16 + (asked.size() + asksPerRow(asked) - 1) / asksPerRow(asked) * ArfKit.SLOT;
    }

    private int listBottom() {
        return LIST_BOTTOM - (surplusButton.visible ? SURPLUS_H : 0);
    }

    private void leftTitle(GuiGraphics g, Component text, @Nullable Component aside) {
        float asideW = aside == null ? 0 : ArfKit.width(aside, ArfKit.Font.LABEL, ArfKit.CAPTION) + 4;
        ArfKit.containerTitle(g, text, PAD, 5, Math.round(LEFT_W - 2 * PAD - asideW));
        if (aside != null) {
            ArfKit.text(g, aside, ArfKit.Font.LABEL, ArfKit.CAPTION, LEFT_W - PAD, 6, ArfTokens.TEXT_MUTED, TutorialPaint.Align.RIGHT);
        }
    }

    private void renderUnlocks(GuiGraphics g) {
        List<ItemStack> items = unlocked(), asked = askedByPicked();
        int width = LEFT_W - 2 * PAD, bottom = listBottom() - asksHeight(asked);
        leftTitle(g, Component.translatable("gui.arffornia.space_elevator.unlocks"),
                items.isEmpty() ? null : Component.translatable("gui.arffornia.space_elevator.unlock_count" + (items.size() == 1 ? ".one" : ""), items.size()));
        if (items.isEmpty()) {
            ArfKit.lines(g, ArfKit.wrap(Component.translatable("gui.arffornia.space_elevator." + (this.menu.details() == null && picked == null ? "no_goal_unlocks" : "no_unlocks")),
                    ArfKit.Font.BODY, ArfKit.CAPTION, width, 6), ArfKit.CAPTION, 12, PAD, LIST_Y, ArfTokens.TEXT_MUTED);
            unlocks.place(PAD, LIST_Y, width, 1, ArfKit.SLOT, 0);
        } else if (isNamed(items)) {
            unlocks.place(PAD, LIST_Y, width, (bottom - LIST_Y) / NAMED_ROW, NAMED_ROW, items.size());
            int room = width - 20 - (unlocks.scrolls() ? ScrollList.BAR_W + 2 : 0);
            for (int i = unlocks.first(); i < unlocks.end(); i++) {
                g.renderItem(items.get(i), PAD, unlocks.rowY(i));
                ArfKit.centredText(g, ArfKit.fit(items.get(i).getHoverName(), ArfKit.Font.BODY, ArfKit.CAPTION, room), ArfKit.Font.BODY, ArfKit.CAPTION, PAD + 20,
                        unlocks.rowY(i), 16, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            }
        } else {
            unlocks.place(PAD, LIST_Y, width, (bottom - LIST_Y) / ArfKit.SLOT, ArfKit.SLOT, (items.size() + GRID_COLUMNS - 1) / GRID_COLUMNS);
            for (int i = unlocks.first() * GRID_COLUMNS; i < Math.min(items.size(), unlocks.end() * GRID_COLUMNS); i++) {
                int x = PAD + 1 + i % GRID_COLUMNS * ArfKit.SLOT, y = unlocks.rowY(i / GRID_COLUMNS) + 1;
                ArfKit.slot(g, x, y);
                g.renderItem(items.get(i), x, y);
            }
        }
        unlocks.renderBar(g);
        if (!asked.isEmpty()) {
            ArfKit.label(g, Component.translatable("gui.arffornia.space_elevator.requirements"), PAD, bottom + 3, width);
            int perRow = asksPerRow(asked);
            for (int i = 0; i < asked.size(); i++) {
                int x = PAD + i % perRow * ASKS_PITCH, y = bottom + 16 + i / perRow * ArfKit.SLOT;
                g.renderItem(asked.get(i), x, y);
                if (perRow == 1) {
                    var name = ArfKit.wrap(Component.translatable("gui.arffornia.space_elevator.asked", asked.get(i).getCount(), asked.get(i).getHoverName()), ArfKit.Font.BODY,
                            ArfKit.CAPTION, width - 20, 2);
                    ArfKit.lines(g, name, ArfKit.CAPTION, 9, x + 20, y + (name.size() == 1 ? 3 : -1), ArfTokens.TEXT);
                    continue;
                }
                ArfKit.centredText(g, Component.translatable("gui.arffornia.space_elevator.stage_number", asked.get(i).getCount()), ArfKit.Font.LABEL, ArfKit.CAPTION, x + 18, y, 16,
                        ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            }
        }
    }

    private static boolean isNamed(List<ItemStack> items) {
        return items.size() <= NAMED_MAX;
    }

    /** Beside the build: its three steps and what each opens; beside the module: how far the stage is. */
    private void renderSite(GuiGraphics g) {
        int width = LEFT_W - 2 * PAD;
        unlocks.place(PAD, LIST_Y, width, 1, ArfKit.SLOT, 0);
        StageModule module = this.menu.module();
        if (module != null) {
            leftTitle(g, Component.translatable("gui.arffornia.space_elevator.milestones"),
                    Component.translatable("gui.arffornia.progress_count", Math.min(module.done(), module.milestonesNeeded()), module.milestonesNeeded()));
            ArfKit.progress(g, PAD, LIST_Y, width, 4, module.milestonesNeeded() == 0 ? 1 : Math.min(1, module.done() / (float) module.milestonesNeeded()));
            String state = canDeliver() ? "module_opens" : module.milestonesMissing() > 0 ? "module_done" : "module_complete";
            ArfKit.lines(g, ArfKit.wrap(Component.translatable("gui.arffornia.space_elevator." + state), ArfKit.Font.BODY, ArfKit.CAPTION, width, 6), ArfKit.CAPTION, 12, PAD,
                    LIST_Y + 11, ArfTokens.TEXT);
            return;
        }
        int built = this.menu.blockEntity.phase();
        leftTitle(g, Component.translatable("gui.arffornia.space_elevator.steps"), Component.translatable("gui.arffornia.progress_count", built, ElevatorPhases.LAST));
        int y = LIST_Y;
        for (int step = 1; step <= ElevatorPhases.LAST; step++) {
            boolean isBuilt = step <= built, isNext = step == built + 1;
            if (isBuilt) {
                ArfKit.check(g, PAD + 5, y + 6, 8, ArfTokens.SECOND_TEXT);
            } else {
                ArfKit.text(g, Component.translatable("gui.arffornia.space_elevator.stage_number", step), ArfKit.Font.LABEL, ArfKit.BODY, PAD + 2, y, isNext ? ArfTokens.ACCENT_TEXT : ArfTokens.TEXT_MUTED,
                        TutorialPaint.Align.LEFT);
            }
            ArfKit.text(g, ArfKit.fit(ElevatorPhases.name(step), ArfKit.Font.LABEL, ArfKit.BODY, width - 14), ArfKit.Font.LABEL, ArfKit.BODY, PAD + 14, y,
                    isNext ? ArfTokens.ACCENT_TEXT : isBuilt ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
            var opens = ArfKit.wrap(Component.translatable("gui.arffornia.space_elevator.opens." + step), ArfKit.Font.BODY, ArfKit.CAPTION, width - 14, 3);
            ArfKit.lines(g, opens, ArfKit.CAPTION, 11, PAD + 14, y + 13, ArfTokens.TEXT_MUTED);
            y += 13 + opens.size() * 11 + 8;
        }
    }

    /** The item drawn at ({@code x}, {@code y}) outside the slots, for its tooltip. */
    private ItemStack pointedAt(int x, int y) {
        if (!buildTab && unlocks.contains(x, y)) {
            List<ItemStack> items = unlocked();
            int row = unlocks.first() + (y - LIST_Y) / ArfKit.SLOT, column = (x - PAD) / ArfKit.SLOT;
            int index = isNamed(items) ? row : column < GRID_COLUMNS ? row * GRID_COLUMNS + column : -1;
            return index >= 0 && index < items.size() ? items.get(index) : ItemStack.EMPTY;
        }
        List<ItemStack> asked = buildTab ? List.of() : askedByPicked();
        int askedY = listBottom() - asksHeight(asked) + 16, over = (y - askedY) / ArfKit.SLOT * asksPerRow(asked) + (asksPerRow(asked) == 1 ? 0 : (x - PAD) / ASKS_PITCH);
        if (y >= askedY && x >= PAD && x < LEFT_W - PAD && over < asked.size()) {
            return asked.get(over).copyWithCount(1);
        }
        List<Card> cards = shownCards();
        if (cards != null && cardRows.contains(x, y)) {
            int index = cardRows.first();
            while (index < cardRows.end() - 1 && y >= cardRows.rowY(index + 1)) {
                index++;
            }
            if (index < cards.size() && x < SIDE + CARD_W && cards.get(index).item() != null) {
                return new ItemStack(cards.get(index).item());
            }
        }
        return ItemStack.EMPTY;
    }
}
