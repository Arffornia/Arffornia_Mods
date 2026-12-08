package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.HudPlacement;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Optional;

/**
 * The HUD of spec 023: the tracker (title, {@code step / total}, objective with its icon, hint, keys), its compact
 * one-line mode, the Tutorial chip of the first 30 minutes and the queue for a tour room. Drawn in the corner of the
 * target line, stacked next to it.
 */
public final class TutorialHud {
    public static final int WIDTH = 232;
    /** The target line's height; the tracker, chip and queue stack on it with {@link #GAP}, same width and edges. */
    public static final int TARGET_H = 20;
    public static final int GAP = 4;
    private static final int HOTBAR_HALF = 91;
    private static final int HOTBAR_CLEARANCE = 52;
    private static final int PAD = 8;
    private static final int ICON = 28;
    private static final int TEXT_X = PAD + ICON + 8;
    private static final long NUDGE_MS = 30_000;

    /** Last drawn chip, for clicks while a screen frees the mouse: {x, y, w, h, closeX}. */
    private static float[] chipBox = new float[0];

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
                g.guiWidth(), g.guiHeight());
        if (right && w < WIDTH) {
            at[0] = HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), 0, WIDTH, h, g.guiWidth(), g.guiHeight())[0] + WIDTH - w;
        }
        return at;
    }

    /** On a narrow screen a bottom corner would cover the hotbar and the status bars above it: the stack goes over them. */
    private static int offsetY(GuiGraphics g) {
        ClientConfig.HudCorner corner = ClientConfig.TARGET_HUD_CORNER.get();
        int offsetY = ClientConfig.TARGET_HUD_OFFSET_Y.get();
        if (corner != ClientConfig.HudCorner.BOTTOM_LEFT && corner != ClientConfig.HudCorner.BOTTOM_RIGHT) {
            return offsetY;
        }
        int x = HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), 0, WIDTH, 0, g.guiWidth(), g.guiHeight())[0];
        boolean overHotbar = x < g.guiWidth() / 2 + HOTBAR_HALF && x + WIDTH > g.guiWidth() / 2 - HOTBAR_HALF;
        return overHotbar ? Math.max(offsetY, HOTBAR_CLEARANCE) : offsetY;
    }

    /** The target line ("Milestone: ..."), in the tracker's panel family: same width, font and edges. */
    public static void targetLine(GuiGraphics g, Component text) {
        int[] at = HudPlacement.position(ClientConfig.TARGET_HUD_CORNER.get(), ClientConfig.TARGET_HUD_OFFSET_X.get(), offsetY(g), WIDTH, TARGET_H,
                g.guiWidth(), g.guiHeight());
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

    private static int[] trackerLayout(GuiGraphics g, List<FormattedText> objective, List<FormattedText> hint, int needs) {
        int h = PAD + 12 + objective.size() * 12 + (hint.isEmpty() ? 0 : 2 + hint.size() * 11) + (needs > 0 ? NEED_ROW : 0)
                + 6 + 4 + 6 + 12 + PAD;
        h = Math.max(h, PAD * 2 + ICON + 26);
        int[] at = place(g, WIDTH, h);
        return new int[] {at[0], at[1], h};
    }

    private static void tracker(GuiGraphics g, TutorialClient client, ClientboundTutorialStepPacket step, float holdProgress) {
        float textW = WIDTH - TEXT_X - PAD;
        Component objective = client.objective();
        Optional<Component> hint = client.hint();
        List<FormattedText> objectiveLines = ArfKit.wrap(objective, ArfKit.Font.UI, ArfKit.BODY, textW, 3);
        List<FormattedText> hintLines = hint.map(h -> ArfKit.wrap(h, ArfKit.Font.BODY, ArfKit.CAPTION, textW, 3)).orElse(List.of());
        List<RecipeProgress.Need> needs = RecipeProgress.isRecipe(client.progress()) && Minecraft.getInstance().player != null
                ? RecipeProgress.of(client.progress(), Minecraft.getInstance().player) : List.of();
        int[] box = trackerLayout(g, objectiveLines, hintLines, needs.size());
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
        if (!needs.isEmpty()) {
            ty += 2;
            needRow(g, needs, x + TEXT_X, ty);
            ty += NEED_ROW - 2;
        }
        ty = Math.max(ty, y + PAD + ICON + 8) + 6;
        segments(g, x + PAD, ty, WIDTH - 2 * PAD, step.step(), step.total());
        ty += 10;
        keysLine(g, x + PAD, ty, holdProgress);
        pose.popPose();
    }

    /** What the recipe still needs: each ingredient's icon and "have / need", teal once there is enough. */
    private static void needRow(GuiGraphics g, List<RecipeProgress.Need> needs, float x, float y) {
        float cx = x;
        for (RecipeProgress.Need need : needs) {
            TutorialPaint.item(g, need.icon(), cx + 8, y + 8, 16);
            Component count = Component.translatable("gui.arffornia.tutorial.need", need.have(), need.need());
            cx += 18 + ArfKit.text(g, count, ArfKit.Font.LABEL, ArfKit.CAPTION, cx + 18, y + 4, need.done() ? ArfTokens.SECOND_TEXT : ArfTokens.ACCENT_TEXT,
                    TutorialPaint.Align.LEFT) + 8;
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

    private static void keysLine(GuiGraphics g, float x, float y, float holdProgress) {
        Component key = TutorialKeys.HINT.getTranslatedKeyMessage();
        int cap = ArfKit.keyCap(g, key, (int) x, (int) y);
        Component label = Component.translatable(holdProgress > 0 ? "gui.arffornia.tutorial.tracker.skipping" : "gui.arffornia.tutorial.tracker.keys");
        float labelEnd = x + cap + 4 + ArfKit.centredText(g, label, ArfKit.Font.BODY, ArfKit.CAPTION, x + cap + 4, y, 12,
                holdProgress > 0 ? ArfTokens.ACCENT_TEXT : ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        Component menu = TutorialKeys.MENU.getTranslatedKeyMessage();
        Component menuText = Component.translatable("gui.arffornia.tutorial.tracker.menu");
        float menuLabel = ArfKit.width(menuText, ArfKit.Font.BODY, ArfKit.CAPTION);
        int menuCap = ArfKit.keyCapWidth(menu);
        float right = x + WIDTH - 2 * PAD;
        if (right - menuLabel - 4 - menuCap > labelEnd + 8) {
            ArfKit.centredText(g, menuText, ArfKit.Font.BODY, ArfKit.CAPTION, right, y, 12, ArfTokens.TEXT_MUTED, TutorialPaint.Align.RIGHT);
            ArfKit.keyCap(g, menu, (int) Math.floor(right - menuLabel - 4 - menuCap), (int) y);
        }
        if (holdProgress > 0) {
            g.fill((int) x, (int) y + 13, (int) (x + cap * holdProgress), (int) y + 15, ArfTokens.ACCENT);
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
        GuiLint.target("chip", x, y, w, h, "");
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
    static boolean click(double mouseX, double mouseY) {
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
