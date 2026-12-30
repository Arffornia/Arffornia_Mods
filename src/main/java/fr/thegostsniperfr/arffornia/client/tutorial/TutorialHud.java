package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.Screen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.HudPlacement;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import fr.thegostsniperfr.arffornia.client.help.Followed;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.tutorial.RocketIsland;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The HUD of spec 023: the tracker (title, {@code step / total}, objective with its icon, hint, keys), its compact
 * one-line mode, the Tutorial chip of the first 30 minutes and the queue for a tour room. Drawn in the corner of the
 * target line, stacked next to it.
 */
public final class TutorialHud {
    /** The stack's two widths: the wide one when it fits 30 % of the window at a scale of 2 or more, else the narrow one. */
    public static final int WIDE = 188;
    public static final int NARROW = 128;
    /** Beside an open screen the tracker takes the column's width up to this one. */
    static final int WIDEST = 236;
    /** The target line's height; the tracker, chip and queue stack on it with {@link #GAP}, same width and edges. */
    public static final int TARGET_H = 15;
    public static final int GAP = 3;
    private static final int COMPACT_H = 24;
    private static final int UNFOLD_H = 16;
    /** The strip in a corner too narrow for two lines of objective. */
    private static final int CORNER_STRIP_H = 34;
    /** Room kept around the tracker beside an open screen. */
    private static final int SCREEN_EDGE = 4;
    /** Vanilla's bottom HUD block: hotbar with offhand slot and attack indicator, XP bar, hearts, food, armor, air. */
    private static final int HOTBAR_HALF = 121;
    /** Its height, up to the action bar line, whose box starts 74 above the bottom edge. */
    public static final int HOTBAR_CLEARANCE = 76;
    private static final int TILE = 18;
    private static final long NUDGE_MS = 30_000;
    static final long POINT_ROUND_MS = 1000;
    static final int POINT_ROUNDS = 4, POINT_FROM = 24;

    /** Last drawn chip, for clicks while a screen frees the mouse: {x, y, w, h, closeX}. */
    private static float[] chipBox = new float[0];
    private static float scale = 1;
    private static int WIDTH = WIDE;
    private static int PAD = 8;
    /** A window too short for the full tracker at GUI scale 2 or more leaves out the hint and the recipe grid rather than shrink text to scale 1. */
    private static boolean lean;
    private static int vw;
    /** Set while the tracker is drawn over a screen: its top-left, instead of its place under the target line. */
    @Nullable
    private static int[] pinned;
    private static int vh;

    private TutorialHud() {
    }

    /** Where the line of the current goal is, in GUI px; null when it is not there. */
    @Nullable
    public static ToastClearance.Area targetLineArea() {
        return Util.getMillis() - targetAreaAt < AREA_KEPT_MS ? targetArea : null;
    }

    /** Where the tracker is, in GUI px, so nothing is drawn under or over it; null when it is not there. */
    @Nullable
    public static ToastClearance.Area trackerArea() {
        return Util.getMillis() - areaAt < AREA_KEPT_MS ? area : null;
    }

    /** Whether the player needs the step's recipe in front of them to fill the open crafting grid. */
    static boolean showsRecipeIn(Screen screen) {
        TutorialClient client = TutorialClient.INSTANCE;
        var player = Minecraft.getInstance().player;
        return screen instanceof CraftingScreen && player != null && RecipeProgress.isRecipe(client.progress())
                && !RecipeProgress.of(client.progress(), player).isEmpty();
    }

    /** Whether the recipe's grid is on screen, for the playthrough. */
    public static boolean showsGrid() {
        return Util.getMillis() - gridAt < AREA_KEPT_MS;
    }

    private static long gridAt = -250;
    private static final long AREA_KEPT_MS = 250;
    @Nullable
    private static ToastClearance.Area area;
    private static long areaAt = -AREA_KEPT_MS;
    @Nullable
    private static ToastClearance.Area targetArea;
    private static long targetAreaAt = -AREA_KEPT_MS;
    private static Rect2i column = new Rect2i(0, 0, 0, 0);
    private static long columnAt = -AREA_KEPT_MS;

    private static boolean compact() {
        return ClientConfig.TUTORIAL_COMPACT.get();
    }

    /** Top-left of a box of this size, next to the target line, in its corner. */
    private static int[] place(GuiGraphics g, int w, int h) {
        if (pinned != null) {
            return pinned;
        }
        ClientConfig.HudCorner corner = ClientConfig.TARGET_HUD_CORNER.get();
        boolean right = corner == ClientConfig.HudCorner.TOP_RIGHT || corner == ClientConfig.HudCorner.BOTTOM_RIGHT;
        int[] at = HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), offsetY(g) + targetHeight() + GAP, w, h,
                vw, vh);
        if (right && w < WIDTH) {
            at[0] = HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), 0, WIDTH, h, vw, vh)[0] + WIDTH - w;
        }
        return at;
    }

    /** When a bottom corner would cover vanilla's hotbar, XP bar, hearts, food, armor or air, the stack goes above them. */
    private static int offsetY(GuiGraphics g) {
        ClientConfig.HudCorner corner = ClientConfig.TARGET_HUD_CORNER.get();
        int offsetY = ClientConfig.TARGET_HUD_OFFSET_Y.get();
        if (corner != ClientConfig.HudCorner.BOTTOM_LEFT && corner != ClientConfig.HudCorner.BOTTOM_RIGHT) {
            return offsetY;
        }
        int x = HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), 0, WIDTH, 0, vw, vh)[0];
        boolean overHotbar = x < vw / 2f + HOTBAR_HALF / scale && x + WIDTH > vw / 2f - HOTBAR_HALF / scale;
        return overHotbar ? Math.max(offsetY, Math.round(HOTBAR_CLEARANCE / scale)) : offsetY;
    }

    /**
     * The HUD's width and fit scale: the largest whole GUI scale, up to the player's, at which the wide or else the narrow
     * stack takes at most 30 % of the window's width and, with the target line and the hotbar's room, fits its height.
     * Pushes the pose; {@link #end} pops it.
     */
    private static void begin(GuiGraphics g) {
        var window = Minecraft.getInstance().getWindow();
        int room = (int) (window.getWidth() * 0.3f);
        int current = Math.max(1, (int) window.getGuiScale());
        int chosen = 1;
        int chosenWidth = NARROW;
        boolean chosenLean = false;
        boolean found = false;
        // Full content at any scale of 2 or more first; lean only when the alternative is text at scale 1.
        search:
        for (boolean l : new boolean[] {false, true}) {
            for (int s = current; s >= 2; s--) {
                for (int w : new int[] {WIDE, NARROW}) {
                    if (w * s <= room && fitsHeight(w, s, l, current, window.getHeight())) {
                        chosen = s;
                        chosenWidth = w;
                        chosenLean = l;
                        found = true;
                        break search;
                    }
                }
            }
        }
        if (!found) {
            chosen = 1;
            chosenWidth = WIDE <= room ? WIDE : NARROW;
            chosenLean = false;
        }
        enter(g, chosenWidth, chosen, chosenLean, current);
    }

    private static void enter(GuiGraphics g, int w, int s, boolean l, int current) {
        lean = l;
        WIDTH = w;
        PAD = WIDTH >= WIDE ? 8 : 6;
        scale = s / (float) current;
        vw = Math.round(g.guiWidth() / scale);
        vh = Math.round(g.guiHeight() / scale);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        FitScale.enter(scale);
    }

    private static boolean fitsHeight(int w, int s, boolean l, int current, int windowHeight) {
        return (stackHeight(w, s, l, current, false) + targetHeight() + GAP + 4) * s + HOTBAR_CLEARANCE * current <= windowHeight;
    }

    private static int stackHeight(int w, int s, boolean l, int current, boolean isBesidePanel) {
        lean = l;
        WIDTH = w;
        PAD = w >= WIDE ? 8 : 6;
        FitScale.enter(s / (float) current);
        try {
            return stackHeight(isBesidePanel);
        } finally {
            FitScale.exit();
        }
    }

    /** Whether the goal line names {@code item} as the next thing to bring. */
    public static boolean isGoalWaitingFor(String item) {
        return GoalReminder.isWaitingFor(item);
    }

    /** The height of what {@link #draw} shows now, at the current {@link #WIDTH}. */
    private static int stackHeight(boolean isBesidePanel) {
        TutorialClient client = TutorialClient.INSTANCE;
        ClientboundTutorialStepPacket step = client.step();
        if (step != null && step.visible()) {
            return compact() ? isBesidePanel ? WIDTH < WIDE ? CORNER_STRIP_H : COMPACT_H : foldedHead(client, step) + UNFOLD_H : trackerHeight(content(client));
        }
        return client.queuePosition() > 0 ? 44 : 20;
    }

    /** A toast's width beside the stack for a window {@code guiWidth} GUI px wide: wide when it stays within 30 % of it. */
    public static int stackWidth(int guiWidth) {
        return WIDE <= guiWidth * 0.3f ? WIDE : NARROW;
    }

    private static void end(GuiGraphics g) {
        FitScale.exit();
        g.pose().popPose();
    }

    /** The target line: "Goal" in the accent, then the goal and what it waits for; without one, what to do to get one. */
    public static void targetLine(GuiGraphics g, ClientboundUpdateTargetNamePacket goal) {
        if (isGoalHidden(goal)) {
            return;
        }
        begin(g);
        drawTargetLine(g, reminder(goal));
        end(g);
    }

    private static GoalReminder reminder(ClientboundUpdateTargetNamePacket goal) {
        Followed picked = followed(goal);
        return picked == null ? GoalReminder.now(goal, isStepShown()) : GoalReminder.following(picked, GoalReminder.now(goal, isStepShown()).title());
    }

    /** What the player picked in the help, but in a tutorial room, where only the lesson counts. */
    @Nullable
    private static Followed followed(ClientboundUpdateTargetNamePacket goal) {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        return goal.kind() == ClientboundUpdateTargetNamePacket.Kind.TOUR || step != null && step.visible() && step.inPlot() ? null : Followed.current();
    }

    private static boolean isGoalHidden(ClientboundUpdateTargetNamePacket goal) {
        Player player = Minecraft.getInstance().player;
        if (player != null && RocketIsland.isOn(player)) {
            return true;
        }
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        return step != null && followed(goal) == null && GoalLine.hidden(goal.kind(), step.visible(), step.waitsOn());
    }

    private static boolean isStepShown() {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        return step != null && step.visible();
    }

    /** For what stands in for the goal line while it steps aside. */
    public static boolean asksForModule() {
        return GoalReminder.asksForModuleNow(SyncedProgressionState.goal(), isStepShown());
    }

    /** The target line's height with what it says under the goal's name, at the current {@link #WIDTH}. */
    private static int targetHeight() {
        ClientboundUpdateTargetNamePacket goal = SyncedProgressionState.goal();
        return isGoalHidden(goal) ? -GAP : targetHeight(reminder(goal));
    }

    private static int targetHeight(GoalReminder shown) {
        int more = wantHeight(shown) + noteLines(shown).size() * NAME_LINE;
        return titleHeight(shown) + (more == 0 ? 0 : more + 3);
    }

    /** Beside its key the title stays on one line. */
    private static List<FormattedText> titleLines(GoalReminder shown) {
        return shown.opensGraph() ? List.of(shown.title()) : ArfKit.wrap(shown.title(), ArfKit.Font.LABEL, BrandPaint.SIZE, WIDTH - 12, 2);
    }

    private static int titleHeight(GoalReminder shown) {
        return TARGET_H + (titleLines(shown).size() - 1) * NAME_LINE;
    }

    private static int wantHeight(GoalReminder shown) {
        return shown.next() == null ? 0 : Math.max(NEED_ROW, wantLines(shown).size() * NAME_LINE) + 2;
    }

    private static List<FormattedText> wantLines(GoalReminder shown) {
        return ArfKit.wrap(Component.translatable("hud.arffornia.target.item", shown.next().given(), shown.next().asked(), shown.next().item().getDescription()),
                ArfKit.Font.LABEL, BrandPaint.SIZE, WIDTH - 12 - WANT_ICON, 3);
    }

    private static List<FormattedText> noteLines(GoalReminder shown) {
        return shown.notes().stream().flatMap(note -> ArfKit.wrap(KeyText.expand(note), ArfKit.Font.BODY, BrandPaint.SIZE, WIDTH - 12, 9).stream()).toList();
    }

    private static final int WANT_ICON = 20;

    /** Pins the goal line of a delivery for screenshots, or lets it follow the game again. */
    public static void showDeliveryForTests(@Nullable ClientboundUpdateTargetNamePacket goal, Item item, int given, int asked) {
        GoalReminder.pin(goal, new GoalReminder.Share(item, given, asked, 0));
    }

    private static void drawTargetLine(GuiGraphics g, GoalReminder shown) {
        int h = targetHeight(shown);
        int[] at = HudPlacement.position(ClientConfig.TARGET_HUD_CORNER.get(), ClientConfig.TARGET_HUD_OFFSET_X.get(), offsetY(g), WIDTH, h,
                vw, vh);
        int x = at[0];
        int y = at[1];
        targetArea = new ToastClearance.Area(x * scale, y * scale, WIDTH * scale, h * scale);
        targetAreaAt = Util.getMillis();
        if (ToastClearance.covers(targetArea)) {
            return;
        }
        BrandPaint.cutBox(g, x, y, WIDTH, h, 3, BrandPaint.HUD_GLASS);
        BrandPaint.cutEdge(g, x, y, WIDTH, h, 3, BrandPaint.LINE);
        GuiLint.box(g, "panel", x, y, WIDTH, h, BrandPaint.EDGE, 0, "", false);
        float leadW = 0;
        if (shown.opensGraph()) {
            leadW = BrandPaint.kbd(g, Keybindings.OPEN_GRAPH_KEY.getTranslatedKeyMessage(), x + 6, y + 1, BrandPaint.ACCENT) + 4;
        } else if (shown.lead() != null && ArfKit.width(shown.lead(), ArfKit.Font.UI, BrandPaint.SIZE) + 4 + ArfKit.width(shown.title(), ArfKit.Font.LABEL, BrandPaint.SIZE) <= WIDTH - 12) {
            leadW = ArfKit.centredText(g, shown.lead(), ArfKit.Font.UI, BrandPaint.SIZE, x + 6, y, TARGET_H, BrandPaint.ACCENT, TutorialPaint.Align.LEFT) + 4;
        }
        List<FormattedText> title = titleLines(shown);
        int under = y + titleHeight(shown);
        if (title.size() > 1) {
            ArfKit.lines(g, title, BrandPaint.SIZE, NAME_LINE, x + 6, y + 3, BrandPaint.TEXT);
        } else {
            ArfKit.centredText(g, ArfKit.fit(shown.title(), ArfKit.Font.LABEL, BrandPaint.SIZE, WIDTH - 12 - leadW), ArfKit.Font.LABEL, BrandPaint.SIZE,
                    x + 6 + leadW, y, TARGET_H, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        }
        if (shown.next() != null) {
            List<FormattedText> lines = wantLines(shown);
            g.renderItem(new ItemStack(shown.next().item()), x + 6, under);
            ArfKit.lines(g, lines, BrandPaint.SIZE, NAME_LINE, x + 6 + WANT_ICON, under + Math.max(0, (NEED_ROW - lines.size() * NAME_LINE) / 2), BrandPaint.TEXT);
        }
        ArfKit.lines(g, noteLines(shown), BrandPaint.SIZE, NAME_LINE, x + 6, under + wantHeight(shown), BrandPaint.MUTED);
        if (followed(SyncedProgressionState.goal()) == null && SyncedProgressionState.goal().kind() == ClientboundUpdateTargetNamePacket.Kind.LESSON) {
            g.fill(x, y + h - 2, x + (int) (WIDTH * TutorialClientEvents.holdProgress()), y + h, BrandPaint.ORANGE);
        }
    }

    /** How far out of the panel the frame that closes in on it is, {@code ms} after the player asked to be shown the panel; -1 once it is over. */
    static int pointerGap(long ms) {
        return ms < 0 || ms >= POINT_ROUNDS * POINT_ROUND_MS ? -1 : Math.round((1 - TutorialPaint.easeOut((ms % POINT_ROUND_MS) / (POINT_ROUND_MS * 0.6f))) * POINT_FROM);
    }

    private static void pointer(GuiGraphics g, int x, int y, int h, long ms) {
        int gap = pointerGap(ms);
        for (int edge = gap; gap >= 0 && edge < gap + 2; edge++) {
            BrandPaint.cutEdge(g, x - edge, y - edge, WIDTH + 2 * edge, h + 2 * edge, 5, BrandPaint.ORANGE);
        }
    }

    private static void tookPlace(int x, int y, int h) {
        area = new ToastClearance.Area(x * scale, y * scale, WIDTH * scale, h * scale);
        areaAt = Util.getMillis();
    }

    /** The HUD's panel: flat and see-through over the world, a plain edge (an orange one while it asks for attention). */
    private static void hudPanel(GuiGraphics g, int x, int y, int w, int h, int border) {
        BrandPaint.cutBox(g, x, y, w, h, 5, BrandPaint.HUD_GLASS);
        BrandPaint.cutEdge(g, x, y, w, h, 5, border);
        GuiLint.box(g, Minecraft.getInstance().screen == null ? "panel" : "tracker", x, y, w, h, border, 0, "", false);
    }

    public static void render(GuiGraphics g, float holdProgress) {
        begin(g);
        draw(g, holdProgress);
        end(g);
    }

    /**
     * The tracker while a container screen is open, clear of its panel ({@code left}..{@code bottom}, GUI px): beside it
     * on the HUD's side or else the other, at the largest whole scale of 2 or more that fits; else in the free
     * {@code corner} the panel leaves; else as a strip under or over it, or in that corner; else not at all, since the outlined control of the step is what matters there.
     */
    public static void renderBeside(GuiGraphics g, int left, int top, int right, int bottom, @Nullable Rect2i corner) {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        if (step == null || !step.visible()) {
            return;
        }
        // Not ToastClearance.keepOut: it counts the widgets other mods add in the corners, which would leave no room at a large scale.
        var window = Minecraft.getInstance().getWindow();
        int current = Math.max(1, (int) window.getGuiScale());
        ClientConfig.HudCorner side = ClientConfig.TARGET_HUD_CORNER.get();
        boolean rightFirst = side == ClientConfig.HudCorner.TOP_RIGHT || side == ClientConfig.HudCorner.BOTTOM_RIGHT;
        boolean atBottom = side == ClientConfig.HudCorner.BOTTOM_LEFT || side == ClientConfig.HudCorner.BOTTOM_RIGHT;
        int smallest = Math.min(2, current);
        for (boolean l : new boolean[] {false, true}) {
            for (int s = current; s >= smallest; s--) {
                for (boolean onRight : new boolean[] {rightFirst, !rightFirst}) {
                    int w = columnWidth(onRight ? window.getWidth() - right * current : left * current, s);
                    if (w < NARROW) {
                        continue;
                    }
                    int h = stackHeight(w, s, l, current, true);
                    if ((h + 2 * SCREEN_EDGE) * s <= window.getHeight()) {
                        column = onRight ? new Rect2i(right, 0, g.guiWidth() - right, g.guiHeight()) : new Rect2i(0, 0, left, g.guiHeight());
                        columnAt = Util.getMillis();
                        enter(g, w, s, l, current);
                        pinned = new int[] {onRight ? vw - w - SCREEN_EDGE : SCREEN_EDGE, atBottom ? vh - h - SCREEN_EDGE : SCREEN_EDGE};
                        drawPinned(g, compact());
                        return;
                    }
                }
            }
        }
        boolean isCornerRight = corner != null && corner.getX() > 0;
        for (boolean l : new boolean[] {false, true}) {
            for (int s = current; corner != null && s >= smallest; s--) {
                int w = columnWidth(corner.getWidth() * current, s);
                if (w >= NARROW && (stackHeight(w, s, l, current, true) + 2 * SCREEN_EDGE) * s <= corner.getHeight() * current) {
                    column = isCornerRight ? new Rect2i(right, 0, g.guiWidth() - right, g.guiHeight()) : new Rect2i(0, 0, left, g.guiHeight());
                    columnAt = Util.getMillis();
                    int h = stackHeight(w, s, l, current, true);
                    enter(g, w, s, l, current);
                    pinned = new int[] {isCornerRight ? vw - w - SCREEN_EDGE : SCREEN_EDGE, vh - h - SCREEN_EDGE};
                    drawPinned(g, compact());
                    return;
                }
            }
        }
        for (int s = current; s >= smallest; s--) {
            int needed = (COMPACT_H + 2 * SCREEN_EDGE) * s;
            boolean under = window.getHeight() - bottom * current >= needed;
            if ((under || top * current >= needed) && (WIDE + 2 * SCREEN_EDGE) * s <= window.getWidth()) {
                enter(g, WIDE, s, false, current);
                // On the right of the panel: other mods keep their buttons in the top left corner.
                pinned = new int[] {Math.min(vw - SCREEN_EDGE, Math.round(right / scale)) - WIDE, under ? Math.round(bottom / scale) + SCREEN_EDGE : Math.round(top / scale) - COMPACT_H - SCREEN_EDGE};
                drawPinned(g, true);
                return;
            }
        }
        for (int s = current; corner != null && s >= smallest; s--) {
            int w = columnWidth(corner.getWidth() * current, s);
            if (w >= NARROW && w < WIDE && (CORNER_STRIP_H + 2 * SCREEN_EDGE) * s <= corner.getHeight() * current) {
                enter(g, w, s, false, current);
                pinned = new int[] {isCornerRight ? vw - w - SCREEN_EDGE : SCREEN_EDGE, vh - CORNER_STRIP_H - SCREEN_EDGE};
                drawPinned(g, true);
                return;
            }
        }
    }

    /** The tracker's width in a column {@code room} window pixels wide: all of it, up to a comfortable line length. */
    static int columnWidth(int room, int scale) {
        return Math.min(WIDEST, room / scale - 2 * SCREEN_EDGE);
    }

    /** The whole side of the open screen the tracker took, in GUI px; JEI leaves it, so its item list never shows around the tracker. */
    public static Optional<Rect2i> screenColumn() {
        return Util.getMillis() - columnAt < AREA_KEPT_MS ? Optional.of(column) : Optional.empty();
    }

    private static void drawPinned(GuiGraphics g, boolean asStrip) {
        TutorialClient client = TutorialClient.INSTANCE;
        try {
            if (asStrip) {
                compactTracker(g, client, client.step(), 0);
            } else {
                tracker(g, client, client.step(), 0);
            }
        } finally {
            pinned = null;
            end(g);
        }
    }

    private static void draw(GuiGraphics g, float holdProgress) {
        TutorialClient client = TutorialClient.INSTANCE;
        ClientboundTutorialStepPacket step = client.step();
        if (step != null && step.visible()) {
            if (compact()) {
                compactTracker(g, client, step, holdProgress);
            } else {
                tracker(g, client, step, holdProgress);
            }
        } else if (client.queuePosition() > 0) {
            queue(g, client);
        } else if (client.chipVisible()) {
            chip(g);
        } else {
            chipBox = new float[0];
        }
    }

    private static final int NEED_ROW = 16;
    /** The height a long item name's second line adds to its row. */
    private static final int NAME_LINE = 10;

    private static final int GRID_CELL = 18;
    private static final int GRID_H = 3 * GRID_CELL + 4;

    private static int textW() {
        return WIDTH - 2 * PAD;
    }

    private record Content(List<FormattedText> objective, List<FormattedText> hint, List<RecipeProgress.Need> needs, List<ItemStack> grid,
                           List<ItemStack> named) {
    }

    private static Content content(TutorialClient client) {
        float textW = textW();
        List<FormattedText> objectiveLines = ArfKit.wrap(client.objective(), ArfKit.Font.DISPLAY, WIDTH >= WIDE ? 11 : 10, textW, 4);
        List<FormattedText> hintLines = lean ? List.<FormattedText>of() : client.hint().map(h -> ArfKit.wrap(h, ArfKit.Font.BODY, BrandPaint.SIZE, textW, 6)).orElse(List.of());
        var player = Minecraft.getInstance().player;
        List<RecipeProgress.Need> needs = RecipeProgress.isRecipe(client.progress()) && player != null
                ? RecipeProgress.of(client.progress(), player) : List.of();
        List<ItemStack> grid = needs.isEmpty() || lean ? List.of() : RecipeProgress.grid(client.progress(), player);
        return new Content(objectiveLines, hintLines, needs, grid, client.namedItems());
    }

    private static int trackerHeight(Content c) {
        return PAD + TILE + 3 + c.objective().size() * 12 + (c.hint().isEmpty() ? 0 : 3 + c.hint().size() * 11)
                + (c.named().isEmpty() ? 0 : 2 + chipsHeight(c.named())) + (c.needs().isEmpty() ? 0 : 2 + needRows(c.needs()) * NEED_ROW - 2)
                + (c.grid().isEmpty() ? 0 : GRID_H) + 5 + keysHeight() + PAD;
    }

    private static void tracker(GuiGraphics g, TutorialClient client, ClientboundTutorialStepPacket step, float holdProgress) {
        Content c = content(client);
        List<FormattedText> objectiveLines = c.objective();
        List<FormattedText> hintLines = c.hint();
        List<RecipeProgress.Need> needs = c.needs();
        List<ItemStack> grid = c.grid();
        List<ItemStack> named = c.named();
        int h = trackerHeight(c);
        int[] at = place(g, WIDTH, h);
        int x = at[0];
        int y = at[1];
        long age = client.stepAgeMs();
        float enter = TutorialPaint.easeOut(age / 350f);
        float pulse = age > NUDGE_MS ? 0.5f + 0.5f * Mth.sin((float) (Util.getMillis() % 1600) / 1600f * Mth.TWO_PI) : 0;

        var pose = g.pose();
        pose.pushPose();
        pose.translate(Math.round((1 - enter) * 24), 0, 0);
        tookPlace(x, y, h);
        hudPanel(g, x, y, WIDTH, h, TitlePainter.lerp(BrandPaint.EDGE, BrandPaint.ORANGE, pulse));
        int tileX = x + PAD;
        int tileY = y + PAD;
        BrandPaint.tile(g, tileX, tileY, TILE, true, client.icon());
        if (client.icon().isEmpty()) {
            ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.step_number", step.step()), ArfKit.Font.STRONG, BrandPaint.SIZE,
                    tileX + TILE / 2f, tileY, TILE, BrandPaint.TEXT, TutorialPaint.Align.CENTER);
        }
        float headX = tileX + TILE + 5;
        float headW = x + WIDTH - PAD - headX;
        Component progressLabel = !client.progress().isEmpty() && !RecipeProgress.isRecipe(client.progress())
                ? Component.translatable("gui.arffornia.tutorial.progress", client.progress()) : null;
        int pw = progressLabel == null ? 0 : BrandPaint.badgeWidth(progressLabel);
        float countW = ArfKit.width(Component.translatable("gui.arffornia.tutorial.tracker.header", "", step.step(), step.total()), ArfKit.Font.UI, BrandPaint.SIZE);
        Component title = ArfKit.fit(step.title(), ArfKit.Font.UI, BrandPaint.SIZE, headW - (pw > 0 ? pw + 4 : 0) - countW);
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.tracker.header", title, step.step(), step.total()), ArfKit.Font.UI, BrandPaint.SIZE, headX,
                tileY, BrandPaint.ACCENT, TutorialPaint.Align.LEFT);
        if (progressLabel != null) {
            BrandPaint.badge(g, progressLabel, x + WIDTH - PAD - pw, tileY - 1, BrandPaint.GOLD, BrandPaint.ORANGE);
        }
        BrandPaint.segments(g, headX, tileY + 13, headW, step.step(), step.total());

        float ty = tileY + TILE + 3;
        ty += ArfKit.lines(g, objectiveLines, WIDTH >= WIDE ? 11 : 10, 12, x + PAD, ty, BrandPaint.TEXT);
        if (!hintLines.isEmpty()) {
            ty += 3;
            ty += ArfKit.lines(g, hintLines, BrandPaint.SIZE, 11, x + PAD, ty, BrandPaint.MUTED);
        }
        if (!named.isEmpty()) {
            ty += 2;
            chipRow(g, named, x + PAD, ty);
            ty += chipsHeight(named);
        }
        if (!needs.isEmpty()) {
            ty += 2;
            needRow(g, needs, x + PAD, ty);
            ty += needRows(needs) * NEED_ROW - 2;
        }
        if (!grid.isEmpty()) {
            ty += 4;
            recipeGrid(g, grid, x + PAD, (int) ty);
            gridAt = Util.getMillis();
            ty += GRID_H - 4;
        }
        keysLine(g, x + PAD, y + h - PAD - keysHeight(), holdProgress);
        pointer(g, x, y, h, client.pointedMs());
        pose.popPose();
    }

    /** The recipe's 3x3 pattern, so the player can lay it out without knowing it. */
    private static void recipeGrid(GuiGraphics g, List<ItemStack> grid, int x, int y) {
        for (int i = 0; i < grid.size(); i++) {
            int cx = x + (i % 3) * GRID_CELL;
            int cy = y + (i / 3) * GRID_CELL;
            ArfKit.slot(g, cx + 1, cy + 1);
            if (!grid.get(i).isEmpty()) {
                g.renderItem(grid.get(i), cx + 1, cy + 1);
            }
        }
    }

    /** An item the step's text names, as its icon and name, so the player can spot it in their hotbar. */
    private static int chipWidth(ItemStack item) {
        return 18 + (int) Math.ceil(ArfKit.width(item.getHoverName(), ArfKit.Font.LABEL, ArfKit.CAPTION)) + 8;
    }

    private static int chipRows(List<ItemStack> items) {
        int rows = items.isEmpty() ? 0 : 1;
        int used = 0;
        for (ItemStack item : items) {
            int w = chipWidth(item);
            if (used > 0 && used + w - 8 > textW()) {
                rows++;
                used = 0;
            }
            used += w;
        }
        return rows;
    }

    private static List<FormattedText> nameLines(ItemStack item) {
        return ArfKit.wrap(item.getHoverName(), ArfKit.Font.LABEL, ArfKit.CAPTION, textW() - 18, 2);
    }

    /** A name over two lines is wider than the row, so it always has a row of its own. */
    private static int chipsHeight(List<ItemStack> items) {
        return chipRows(items) * NEED_ROW + items.stream().mapToInt(item -> (nameLines(item).size() - 1) * NAME_LINE).sum();
    }

    private static void chipRow(GuiGraphics g, List<ItemStack> items, float x, float y) {
        float cx = x;
        float cy = y;
        for (ItemStack item : items) {
            int w = chipWidth(item);
            if (cx > x && cx - x + w - 8 > textW()) {
                cx = x;
                cy += NEED_ROW;
            }
            TutorialPaint.item(g, item, cx + 8, cy + 8, 16);
            List<FormattedText> name = nameLines(item);
            ArfKit.lines(g, name, ArfKit.CAPTION, NAME_LINE, cx + 18, cy + 4, BrandPaint.ACCENT);
            cy += (name.size() - 1) * NAME_LINE;
            cx += w;
        }
    }

    /** What the recipe still needs: each ingredient's icon and "have / need", teal once there is enough. */
    private static int needWidth(RecipeProgress.Need need) {
        Component count = Component.translatable("gui.arffornia.tutorial.need", need.have(), need.need());
        return 18 + (int) Math.ceil(ArfKit.width(count, ArfKit.Font.LABEL, ArfKit.CAPTION)) + 8;
    }

    private static int needRows(List<RecipeProgress.Need> needs) {
        int rows = needs.isEmpty() ? 0 : 1;
        int used = 0;
        for (RecipeProgress.Need need : needs) {
            int w = needWidth(need);
            if (used > 0 && used + w - 8 > textW()) {
                rows++;
                used = 0;
            }
            used += w;
        }
        return rows;
    }

    private static void needRow(GuiGraphics g, List<RecipeProgress.Need> needs, float x, float y) {
        float cx = x;
        float cy = y;
        for (RecipeProgress.Need need : needs) {
            int w = needWidth(need);
            if (cx > x && cx - x + w - 8 > textW()) {
                cx = x;
                cy += NEED_ROW;
            }
            TutorialPaint.item(g, need.icon(), cx + 8, cy + 8, 16);
            Component count = Component.translatable("gui.arffornia.tutorial.need", need.have(), need.need());
            ArfKit.text(g, count, ArfKit.Font.LABEL, ArfKit.CAPTION, cx + 18, cy + 4, need.done() ? BrandPaint.MUTED : BrandPaint.ACCENT,
                    TutorialPaint.Align.LEFT);
            cx += w;
        }
    }

    private static int keyColumn() {
        return Math.max(BrandPaint.kbdWidth(TutorialKeys.MENU.getTranslatedKeyMessage()), BrandPaint.kbdWidth(TutorialKeys.HINT.getTranslatedKeyMessage()));
    }

    private static List<FormattedText> holdLines() {
        return ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.tracker.hold"), ArfKit.Font.BODY, BrandPaint.SIZE, textW() - keyColumn() - 4, 3);
    }

    private static int holdRowHeight() {
        return Math.max(13, holdLines().size() * 11 + 1);
    }

    private static int keysHeight() {
        return 13 + 2 + 13 + 2 + holdRowHeight();
    }

    /**
     * The key hints, one per row: the menu key (the way back for a lost player), the hint key's tap (collapse) and its
     * hold (skip the step), at every window size.
     */
    private static void keysLine(GuiGraphics g, float x, float y, float holdProgress) {
        int labelX = (int) x + keyColumn() + 4;
        BrandPaint.kbd(g, TutorialKeys.MENU.getTranslatedKeyMessage(), (int) x, (int) y, BrandPaint.ACCENT);
        ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tracker.menu"), ArfKit.Font.BODY, BrandPaint.SIZE, labelX, y, 13,
                BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        Component key = TutorialKeys.HINT.getTranslatedKeyMessage();
        float y2 = y + 15;
        // While a basic tip takes the tap, the card does not offer the same key for something else.
        if (holdProgress > 0 || !TipToast.takesHintKey()) {
            BrandPaint.kbd(g, key, (int) x, (int) y2, BrandPaint.ACCENT);
            Component tap = Component.translatable(holdProgress > 0 ? "gui.arffornia.tutorial.tracker.skipping" : "gui.arffornia.tutorial.tracker.keys");
            ArfKit.centredText(g, ArfKit.fit(tap, ArfKit.Font.BODY, BrandPaint.SIZE, textW() - keyColumn() - 4), ArfKit.Font.BODY, BrandPaint.SIZE, labelX, y2,
                    13, holdProgress > 0 ? BrandPaint.ACCENT : BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        }
        float y3 = y2 + 15;
        int rowH = holdRowHeight();
        int cap = BrandPaint.kbd(g, key, (int) x, (int) (y3 + (rowH - 13) / 2f), BrandPaint.ACCENT);
        List<FormattedText> lines = holdLines();
        if (lines.size() == 1) {
            ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tracker.hold"), ArfKit.Font.BODY, BrandPaint.SIZE, labelX, y3, 13,
                    BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        } else {
            ArfKit.lines(g, lines, BrandPaint.SIZE, 11, labelX, y3 + 1, BrandPaint.MUTED);
        }
        if (holdProgress > 0) {
            int by = (int) (y3 + (rowH - 13) / 2f) + 13;
            g.fill((int) x, by, (int) (x + cap * holdProgress), by + 2, BrandPaint.ORANGE);
        }
    }

    private static float compactLineWidth(float counterWidth) {
        return WIDTH - 3 - TILE - 5 - counterWidth - 4 - PAD;
    }

    /** The folded tracker above its key: as many lines as the objective takes. */
    private static int foldedHead(TutorialClient client, ClientboundTutorialStepPacket step) {
        Component counter = Component.translatable("gui.arffornia.tutorial.tracker.counter", step.step(), step.total());
        float lineW = compactLineWidth(ArfKit.width(counter, ArfKit.Font.UI, BrandPaint.SIZE));
        return Math.max(COMPACT_H, 4 + 10 * ArfKit.wrap(client.objective(), ArfKit.Font.DISPLAY, BrandPaint.SIZE, lineW, 9).size());
    }

    private static void compactTracker(GuiGraphics g, TutorialClient client, ClientboundTutorialStepPacket step, float holdProgress) {
        Component counter = Component.translatable("gui.arffornia.tutorial.tracker.counter", step.step(), step.total());
        float counterW = ArfKit.width(counter, ArfKit.Font.UI, BrandPaint.SIZE);
        boolean isCornerStrip = pinned != null && WIDTH < WIDE;
        boolean isFolded = pinned == null;
        int lineH = isCornerStrip ? CORNER_STRIP_H : isFolded ? foldedHead(client, step) : COMPACT_H;
        int h = lineH + (isFolded ? UNFOLD_H : 0);
        int[] at = place(g, WIDTH, h);
        int x = at[0];
        int y = at[1];
        tookPlace(x, y, h);
        hudPanel(g, x, y, WIDTH, h, BrandPaint.EDGE);
        pointer(g, x, y, h, client.pointedMs());
        BrandPaint.tile(g, x + 3, y + 3, TILE, true, client.icon());
        float lineW = compactLineWidth(counterW);
        if (ArfKit.width(client.objective(), ArfKit.Font.DISPLAY, BrandPaint.SIZE) > lineW) {
            ArfKit.lines(g, ArfKit.wrap(client.objective(), ArfKit.Font.DISPLAY, BrandPaint.SIZE, lineW, isFolded ? 9 : isCornerStrip ? 3 : 2), BrandPaint.SIZE, 10, x + 3 + TILE + 5, y + 2, BrandPaint.TEXT);
        } else {
            ArfKit.centredText(g, ArfKit.fit(client.objective(), ArfKit.Font.DISPLAY, BrandPaint.SIZE, lineW), ArfKit.Font.DISPLAY, BrandPaint.SIZE,
                    x + 3 + TILE + 5, y, lineH, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        }
        ArfKit.centredText(g, counter, ArfKit.Font.UI, BrandPaint.SIZE, x + WIDTH - PAD, y, lineH, BrandPaint.ACCENT, TutorialPaint.Align.RIGHT);
        if (isFolded) {
            int keyW = BrandPaint.kbd(g, TutorialKeys.HINT.getTranslatedKeyMessage(), x + 3, y + lineH, BrandPaint.ACCENT);
            Component unfold = Component.translatable("gui.arffornia.tutorial.tracker.unfold");
            ArfKit.centredText(g, ArfKit.fit(unfold, ArfKit.Font.BODY, BrandPaint.SIZE, WIDTH - 3 - keyW - 5 - PAD), ArfKit.Font.BODY, BrandPaint.SIZE, x + 3 + keyW + 5, y + lineH, 13,
                    BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        }
        if (holdProgress > 0) {
            g.fill(x, y + h - 2, x + (int) (WIDTH * holdProgress), y + h, BrandPaint.ORANGE);
        }
    }

    private static void chip(GuiGraphics g) {
        Component label = Component.translatable("gui.arffornia.tutorial.chip");
        Component key = TutorialKeys.MENU.getTranslatedKeyMessage();
        float labelW = ArfKit.width(label, ArfKit.Font.DISPLAY, BrandPaint.SIZE);
        int keyW = BrandPaint.kbdWidth(key);
        int w = (int) Math.ceil(26 + labelW + 6 + keyW + 18);
        int h = 20;
        int[] at = place(g, w, h);
        int x = at[0];
        int y = at[1];
        hudPanel(g, x, y, w, h, BrandPaint.EDGE);
        BrandPaint.tile(g, x + 4, y + 3, 14, true, ItemStack.EMPTY);
        ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, BrandPaint.SIZE, x + 11, y + 3, 14,
                BrandPaint.TEXT, TutorialPaint.Align.CENTER);
        ArfKit.centredText(g, label, ArfKit.Font.DISPLAY, BrandPaint.SIZE, x + 24, y, h, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        BrandPaint.kbd(g, key, (int) Math.ceil(x + 24 + labelW + 6), y + 3, BrandPaint.ACCENT);
        ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.close_mark"), ArfKit.Font.STRONG, BrandPaint.SIZE, x + w - 9, y, h,
                BrandPaint.MUTED, TutorialPaint.Align.CENTER);
        chipBox = new float[] {x, y, w, h, x + w - 16};
        GuiLint.target(g, "chip", x, y, w, h, "");
    }

    private static void queue(GuiGraphics g, TutorialClient client) {
        int position = client.queuePosition();
        Component title = Component.translatable(position <= 1 ? "gui.arffornia.tutorial.queue.next" : "gui.arffornia.tutorial.queue.title");
        Component detail = position <= 1 ? Component.translatable("gui.arffornia.tutorial.queue.preparing")
                : Component.translatable("gui.arffornia.tutorial.queue.position", position, client.queueMinutes());
        List<FormattedText> lines = ArfKit.wrap(detail, ArfKit.Font.BODY, ArfKit.CAPTION, WIDTH - 40, 2);
        int h = 8 + 12 + lines.size() * 11 + 8;
        int[] at = place(g, WIDTH, h);
        int x = at[0];
        int y = at[1];
        hudPanel(g, x, y, WIDTH, h, BrandPaint.EDGE);
        float spin = (Util.getMillis() % 1200) / 1200f;
        for (int i = 0; i < 3; i++) {
            float k = (spin + i / 3f) % 1f;
            TitlePainter.disc(g, x + 10 + i * 6, y + h / 2f, 1.6f + 1.2f * Mth.sin(k * Mth.PI), BrandPaint.ACCENT, BrandPaint.ACCENT);
        }
        ArfKit.text(g, ArfKit.fit(title, ArfKit.Font.UI, ArfKit.BODY, WIDTH - 40), ArfKit.Font.UI, ArfKit.BODY, x + 32, y + 8, ArfTokens.TEXT,
                TutorialPaint.Align.LEFT);
        ArfKit.lines(g, lines, ArfKit.CAPTION, 11, x + 32, y + 20, ArfTokens.TEXT_MUTED);
    }

    /** A click on the chip while a screen frees the mouse: opens the menu, or closes the chip on its cross. */
    static boolean click(double realX, double realY) {
        double mouseX = realX / scale;
        double mouseY = realY / scale;
        if (chipBox.length == 0 || mouseX < chipBox[0] || mouseX > chipBox[0] + chipBox[2] || mouseY < chipBox[1] || mouseY > chipBox[1] + chipBox[3]) {
            return false;
        }
        if (mouseX >= chipBox[4]) {
            TutorialClient.INSTANCE.closeChip();
        } else {
            TutorialMenuScreen.open("");
        }
        chipBox = new float[0];
        return true;
    }
}
