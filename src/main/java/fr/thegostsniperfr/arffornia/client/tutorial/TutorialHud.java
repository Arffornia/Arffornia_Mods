package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.HudPlacement;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/**
 * The HUD of spec 023: the tracker (title, {@code step / total}, objective with its icon, hint, keys), its compact
 * one-line mode, the Tutorial chip of the first 30 minutes and the queue for a tour room. Drawn in the corner of the
 * target line, stacked next to it.
 */
public final class TutorialHud {
    /** At most 30 % of the window, so the stack never reaches the crosshair; see {@link #begin}. */
    public static final int WIDTH = 192;
    /** The target line's height; the tracker, chip and queue stack on it with {@link #GAP}, same width and edges. */
    public static final int TARGET_H = 20;
    public static final int GAP = 4;
    /** Vanilla's bottom HUD block: hotbar with offhand slot and attack indicator, XP bar, hearts, food, armor, air. */
    private static final int HOTBAR_HALF = 121;
    private static final int HOTBAR_CLEARANCE = 60;
    private static final int PAD = 8;
    private static final int ICON = 28;
    private static final int TEXT_X = PAD + ICON + 8;
    private static final long NUDGE_MS = 30_000;

    /** Last drawn chip, for clicks while a screen frees the mouse: {x, y, w, h, closeX}. */
    private static float[] chipBox = new float[0];
    private static float scale = 1;
    private static int vw;
    private static int vh;

    private TutorialHud() {
    }

    private static boolean compact() {
        return ClientConfig.TUTORIAL_COMPACT.get();
    }

    /** Top-left of a box of this size, next to the target line, in its corner. */
    private static int[] place(GuiGraphics g, int w, int h) {
        ClientConfig.HudCorner corner = ClientConfig.TARGET_HUD_CORNER.get();
        boolean right = corner == ClientConfig.HudCorner.TOP_RIGHT || corner == ClientConfig.HudCorner.BOTTOM_RIGHT;
        int[] at = HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), offsetY(g) + TARGET_H + GAP, w, h,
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
     * The HUD's fit scale: the largest whole GUI scale, up to the player's, at which a {@link #WIDTH} panel takes at most
     * 30 % of the window. Pushes the pose; {@link #end} pops it.
     */
    private static void begin(GuiGraphics g) {
        var window = Minecraft.getInstance().getWindow();
        scale = FitScale.of(WIDTH, 0, (int) (window.getWidth() * 0.3f), Integer.MAX_VALUE);
        vw = Math.round(g.guiWidth() / scale);
        vh = Math.round(g.guiHeight() / scale);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        FitScale.enter(scale);
    }

    private static void end(GuiGraphics g) {
        FitScale.exit();
        g.pose().popPose();
    }

    /** The target line ("Milestone: ..."), in the tracker's panel family: same width, font and edges. */
    public static void targetLine(GuiGraphics g, Component text) {
        begin(g);
        drawTargetLine(g, text);
        end(g);
    }

    private static void drawTargetLine(GuiGraphics g, Component text) {
        int[] at = HudPlacement.position(ClientConfig.TARGET_HUD_CORNER.get(), ClientConfig.TARGET_HUD_OFFSET_X.get(), offsetY(g), WIDTH, TARGET_H,
                vw, vh);
        hudPanel(g, at[0], at[1], WIDTH, TARGET_H, ArfTokens.BORDER);
        g.fill(at[0], at[1] + ArfKit.CUT, at[0] + 2, at[1] + TARGET_H - ArfKit.CUT, ArfTokens.ACCENT);
        ArfKit.centredText(g, ArfKit.fit(text, ArfKit.Font.UI, ArfKit.BODY, WIDTH - 2 * PAD), ArfKit.Font.UI, ArfKit.BODY, at[0] + PAD, at[1], TARGET_H,
                ArfTokens.TEXT, TutorialPaint.Align.LEFT);
    }

    /** The HUD's panel: the kit's chamfered surface, a little see-through over the world. */
    private static void hudPanel(GuiGraphics g, int x, int y, int w, int h, int border) {
        ArfKit.framed(g, x, y, w, h, ArfKit.CUT, ArfKit.CUT, ArfKit.CUT, ArfKit.CUT, border, 0xEB000000 | (ArfTokens.SURFACE & 0xFFFFFF));
        GuiLint.box(g, "panel", x, y, w, h, border, 0, "", false);
    }

    public static void render(GuiGraphics g, float holdProgress) {
        begin(g);
        draw(g, holdProgress);
        end(g);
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

    private static final int GRID_CELL = 18;
    private static final int GRID_H = 3 * GRID_CELL + 4;

    private static int[] trackerLayout(GuiGraphics g, List<FormattedText> objective, List<FormattedText> hint, int chips, int needs, boolean grid) {
        int h = PAD + 12 + objective.size() * 12 + (hint.isEmpty() ? 0 : 2 + hint.size() * 11) + (chips == 0 ? 0 : 2 + chips * NEED_ROW)
                + needs * NEED_ROW + (grid ? GRID_H : 0)
                + 6 + 4 + 6 + keysHeight() + PAD;
        h = Math.max(h, PAD * 2 + ICON + 26);
        int[] at = place(g, WIDTH, h);
        return new int[] {at[0], at[1], h};
    }

    private static void tracker(GuiGraphics g, TutorialClient client, ClientboundTutorialStepPacket step, float holdProgress) {
        float textW = WIDTH - TEXT_X - PAD;
        Component objective = client.objective();
        Optional<Component> hint = client.hint();
        List<FormattedText> objectiveLines = ArfKit.wrap(objective, ArfKit.Font.UI, ArfKit.BODY, textW, 4);
        List<FormattedText> hintLines = hint.map(h -> ArfKit.wrap(h, ArfKit.Font.BODY, ArfKit.CAPTION, textW, 4)).orElse(List.of());
        List<RecipeProgress.Need> needs = RecipeProgress.isRecipe(client.progress()) && Minecraft.getInstance().player != null
                ? RecipeProgress.of(client.progress(), Minecraft.getInstance().player) : List.of();
        List<ItemStack> grid = needs.isEmpty() ? List.of() : RecipeProgress.grid(client.progress(), Minecraft.getInstance().player);
        List<ItemStack> named = client.namedItems();
        int[] box = trackerLayout(g, objectiveLines, hintLines, chipRows(named), needRows(needs), !grid.isEmpty());
        int x = box[0];
        int y = box[1];
        int h = box[2];
        long age = client.stepAgeMs();
        float enter = TutorialPaint.easeOut(age / 350f);
        float pulse = age > NUDGE_MS ? 0.5f + 0.5f * Mth.sin((float) (Util.getMillis() % 1600) / 1600f * Mth.TWO_PI) : 0;

        var pose = g.pose();
        pose.pushPose();
        pose.translate(Math.round((1 - enter) * 24), 0, 0);
        hudPanel(g, x, y, WIDTH, h, TitlePainter.lerp(ArfTokens.BORDER, ArfTokens.ACCENT, pulse));
        g.fill(x + ArfKit.CUT, y, x + WIDTH - ArfKit.CUT, y + 2, ArfTokens.ACCENT);
        if (enter < 1) {
            g.fill(x, y, x + WIDTH, y + h, TitlePainter.alpha(0.35f * (1 - enter), ArfTokens.ACCENT));
        }

        float iconY = y + PAD + 4 + ICON / 2f;
        TutorialPaint.hexPlate(g, x + PAD + ICON / 2f, iconY, ICON + 4, true, pulse);
        TutorialPaint.item(g, client.icon(), x + PAD + ICON / 2f, iconY, 16);
        if (client.icon().isEmpty()) {
            ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.step_number", step.step()), ArfKit.Font.STRONG, ArfKit.TITLE,
                    x + PAD + ICON / 2f, iconY - 6, ArfTokens.TEXT, TutorialPaint.Align.CENTER);
        }

        float ty = y + PAD;
        Component progressLabel = !client.progress().isEmpty() && !RecipeProgress.isRecipe(client.progress())
                ? Component.translatable("gui.arffornia.tutorial.progress", client.progress()) : null;
        int pw = progressLabel == null ? 0 : ArfKit.snap(ArfKit.width(progressLabel, ArfKit.Font.LABEL, ArfKit.CAPTION) + 12);
        Component header = Component.translatable("gui.arffornia.tutorial.tracker.header", step.title(), step.step(), step.total());
        ArfKit.text(g, ArfKit.fit(header, ArfKit.Font.LABEL, ArfKit.CAPTION, textW - (pw > 0 ? pw + 4 : 0)), ArfKit.Font.LABEL, ArfKit.CAPTION,
                x + TEXT_X, ty, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
        if (progressLabel != null) {
            ArfKit.badge(g, progressLabel, x + WIDTH - PAD - pw, y + PAD - 2, ArfTokens.SECOND);
        }
        ty += 12;
        ty += ArfKit.lines(g, objectiveLines, ArfKit.BODY, 12, x + TEXT_X, ty, ArfTokens.TEXT);
        if (!hintLines.isEmpty()) {
            ty += 2;
            ty += ArfKit.lines(g, hintLines, ArfKit.CAPTION, 11, x + TEXT_X, ty, ArfTokens.TEXT_MUTED);
        }
        if (!named.isEmpty()) {
            ty += 2;
            chipRow(g, named, x + TEXT_X, ty);
            ty += chipRows(named) * NEED_ROW;
        }
        if (!needs.isEmpty()) {
            ty += 2;
            needRow(g, needs, x + TEXT_X, ty);
            ty += needRows(needs) * NEED_ROW - 2;
        }
        if (!grid.isEmpty()) {
            ty += 4;
            recipeGrid(g, grid, x + TEXT_X, (int) ty);
            ty += GRID_H - 4;
        }
        ty = Math.max(ty, y + PAD + ICON + 8) + 6;
        segments(g, x + PAD, ty, WIDTH - 2 * PAD, step.step(), step.total());
        ty += 10;
        keysLine(g, x + PAD, ty, holdProgress);
        pose.popPose();
    }

    /** The recipe's 3x3 pattern, so the player can lay it out without knowing it. */
    private static void recipeGrid(GuiGraphics g, List<ItemStack> grid, int x, int y) {
        for (int i = 0; i < grid.size(); i++) {
            int cx = x + (i % 3) * GRID_CELL;
            int cy = y + (i / 3) * GRID_CELL;
            ArfKit.slot(g, cx, cy);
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
            if (used > 0 && used + w - 8 > WIDTH - TEXT_X - PAD) {
                rows++;
                used = 0;
            }
            used += w;
        }
        return rows;
    }

    private static void chipRow(GuiGraphics g, List<ItemStack> items, float x, float y) {
        float cx = x;
        float cy = y;
        for (ItemStack item : items) {
            int w = chipWidth(item);
            if (cx > x && cx - x + w - 8 > WIDTH - TEXT_X - PAD) {
                cx = x;
                cy += NEED_ROW;
            }
            TutorialPaint.item(g, item, cx + 8, cy + 8, 16);
            ArfKit.text(g, ArfKit.fit(item.getHoverName(), ArfKit.Font.LABEL, ArfKit.CAPTION, WIDTH - TEXT_X - PAD - 18), ArfKit.Font.LABEL,
                    ArfKit.CAPTION, cx + 18, cy + 4, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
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
            if (used > 0 && used + w - 8 > WIDTH - TEXT_X - PAD) {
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
            if (cx > x && cx - x + w - 8 > WIDTH - TEXT_X - PAD) {
                cx = x;
                cy += NEED_ROW;
            }
            TutorialPaint.item(g, need.icon(), cx + 8, cy + 8, 16);
            Component count = Component.translatable("gui.arffornia.tutorial.need", need.have(), need.need());
            ArfKit.text(g, count, ArfKit.Font.LABEL, ArfKit.CAPTION, cx + 18, cy + 4, need.done() ? ArfTokens.SECOND_TEXT : ArfTokens.ACCENT_TEXT,
                    TutorialPaint.Align.LEFT);
            cx += w;
        }
    }

    private static void segments(GuiGraphics g, float x, float y, float w, int current, int total) {
        if (total <= 0) {
            return;
        }
        float gap = 2;
        float seg = (w - gap * (total - 1)) / total;
        for (int i = 0; i < total; i++) {
            int colour = i + 1 < current ? ArfTokens.ACCENT : i + 1 == current ? ArfKit.GOLD : ArfTokens.PLUM_700;
            ArfKit.chamfer(g, x + i * (seg + gap), y, seg, 4, 0, 2, 0, 2, colour);
        }
    }

    private static boolean keysOnOneRow(float holdProgress) {
        Component hintLabel = Component.translatable(holdProgress > 0 ? "gui.arffornia.tutorial.tracker.skipping" : "gui.arffornia.tutorial.tracker.keys");
        float hintW = ArfKit.keyCapWidth(TutorialKeys.HINT.getTranslatedKeyMessage()) + 4 + ArfKit.width(hintLabel, ArfKit.Font.BODY, ArfKit.CAPTION);
        float menuW = ArfKit.keyCapWidth(TutorialKeys.MENU.getTranslatedKeyMessage()) + 4
                + ArfKit.width(Component.translatable("gui.arffornia.tutorial.tracker.menu"), ArfKit.Font.BODY, ArfKit.CAPTION);
        return hintW + 8 + menuW <= WIDTH - 2 * PAD;
    }

    private static List<FormattedText> hintLabelLines(float holdProgress) {
        Component label = Component.translatable(holdProgress > 0 ? "gui.arffornia.tutorial.tracker.skipping" : "gui.arffornia.tutorial.tracker.keys");
        float room = WIDTH - 2 * PAD - ArfKit.keyCapWidth(TutorialKeys.HINT.getTranslatedKeyMessage()) - 4;
        return ArfKit.wrap(label, ArfKit.Font.BODY, ArfKit.CAPTION, room, 2);
    }

    private static int keysHeight() {
        return keysOnOneRow(0) ? 12 : 16 + Math.max(12, hintLabelLines(0).size() * 11 + 1);
    }

    /** The key hints: the menu key always (the way back for a lost player), then the hint key; one row when they fit. */
    private static void keysLine(GuiGraphics g, float x, float y, float holdProgress) {
        boolean oneRow = keysOnOneRow(0);
        Component menu = TutorialKeys.MENU.getTranslatedKeyMessage();
        int menuCap = ArfKit.keyCap(g, menu, (int) x, (int) y);
        ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tracker.menu"), ArfKit.Font.BODY, ArfKit.CAPTION, x + menuCap + 4, y, 12,
                ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        Component key = TutorialKeys.HINT.getTranslatedKeyMessage();
        Component label = Component.translatable(holdProgress > 0 ? "gui.arffornia.tutorial.tracker.skipping" : "gui.arffornia.tutorial.tracker.keys");
        List<FormattedText> lines = hintLabelLines(holdProgress);
        float labelW = ArfKit.width(label, ArfKit.Font.BODY, ArfKit.CAPTION);
        int capW = ArfKit.keyCapWidth(key);
        float hintX = (float) Math.floor(oneRow ? x + WIDTH - 2 * PAD - labelW - 4 - capW : x);
        float hintY = oneRow ? y : y + 16;
        int cap = ArfKit.keyCap(g, key, (int) hintX, (int) hintY);
        int colour = holdProgress > 0 ? ArfTokens.ACCENT_TEXT : ArfTokens.TEXT_MUTED;
        if (lines.size() == 1) {
            ArfKit.centredText(g, label, ArfKit.Font.BODY, ArfKit.CAPTION, hintX + cap + 4, hintY, 12, colour,
                    TutorialPaint.Align.LEFT);
        } else {
            ArfKit.lines(g, lines, ArfKit.CAPTION, 11, hintX + cap + 4, hintY + 1, colour);
        }
        if (holdProgress > 0) {
            g.fill((int) hintX, (int) hintY + 13, (int) (hintX + cap * holdProgress), (int) hintY + 15, ArfTokens.ACCENT);
        }
    }

    private static void compactTracker(GuiGraphics g, TutorialClient client, ClientboundTutorialStepPacket step, float holdProgress) {
        Component counter = Component.translatable("gui.arffornia.tutorial.tracker.counter", step.step(), step.total());
        float counterW = ArfKit.width(counter, ArfKit.Font.LABEL, ArfKit.CAPTION);
        int h = 24;
        int[] at = place(g, WIDTH, h);
        int x = at[0];
        int y = at[1];
        hudPanel(g, x, y, WIDTH, h, ArfTokens.BORDER);
        g.fill(x, y + ArfKit.CUT, x + 2, y + h - ArfKit.CUT, ArfTokens.ACCENT);
        TutorialPaint.item(g, client.icon(), x + 16, y + h / 2f, 16);
        Component line = ArfKit.fit(client.objective(), ArfKit.Font.UI, ArfKit.BODY, WIDTH - 32 - counterW - 16);
        ArfKit.centredText(g, line, ArfKit.Font.UI, ArfKit.BODY, x + 28, y, h, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.centredText(g, counter, ArfKit.Font.LABEL, ArfKit.CAPTION, x + WIDTH - PAD, y, h, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.RIGHT);
        if (holdProgress > 0) {
            g.fill(x, y + h - 2, x + (int) (WIDTH * holdProgress), y + h, ArfTokens.ACCENT);
        }
    }

    private static void chip(GuiGraphics g) {
        Component label = Component.translatable("gui.arffornia.tutorial.chip");
        Component key = TutorialKeys.MENU.getTranslatedKeyMessage();
        float labelW = ArfKit.width(label, ArfKit.Font.UI, ArfKit.BODY);
        int keyW = ArfKit.keyCapWidth(key);
        int w = ArfKit.snap(24 + labelW + 6 + keyW + 20);
        int h = 20;
        int[] at = place(g, w, h);
        int x = at[0];
        int y = at[1];
        float breathe = 0.5f + 0.5f * Mth.sin((float) (Util.getMillis() % 3000) / 3000f * Mth.TWO_PI);
        hudPanel(g, x, y, w, h, TitlePainter.lerp(ArfTokens.BORDER, ArfTokens.ACCENT, 0.35f + 0.4f * breathe));
        TutorialPaint.hexPlate(g, x + 12, y + h / 2f, 14, true, 0);
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.CAPTION, x + 12, y + h / 2f - 4.5f,
                ArfTokens.TEXT, TutorialPaint.Align.CENTER);
        ArfKit.centredText(g, label, ArfKit.Font.UI, ArfKit.BODY, x + 24, y, h, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.keyCap(g, key, (int) Math.ceil(x + 24 + labelW + 6), y + 4);
        ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.close_mark"), ArfKit.Font.STRONG, ArfKit.CAPTION, x + w - 9, y, h,
                ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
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
        hudPanel(g, x, y, WIDTH, h, ArfTokens.BORDER);
        g.fill(x + ArfKit.CUT, y, x + WIDTH - ArfKit.CUT, y + 2, ArfTokens.SECOND);
        float spin = (Util.getMillis() % 1200) / 1200f;
        for (int i = 0; i < 3; i++) {
            float k = (spin + i / 3f) % 1f;
            TitlePainter.disc(g, x + 10 + i * 6, y + h / 2f, 1.6f + 1.2f * Mth.sin(k * Mth.PI), ArfTokens.SECOND, ArfTokens.SECOND);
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
