package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.HudPlacement;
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
 * one-line mode, the Tutorial chip (until a tutorial starts or the player closes it) and the queue for a tour room. Drawn in the corner of the
 * target line, stacked next to it.
 */
public final class TutorialHud {
    static final int WIDTH = 196;
    private static final int PAD = 7;
    private static final int ICON = 26;
    private static final int TEXT_X = PAD + ICON + 7;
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
        return HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), ClientConfig.TARGET_HUD_OFFSET_Y.get() + 14, w, h,
                g.guiWidth(), g.guiHeight());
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

    private static final int NEED_ROW = 15;
    private static final int GRID_CELL = 12;
    private static final int GRID_ROWS = 3 * GRID_CELL + 4;

    private static int[] trackerLayout(GuiGraphics g, List<FormattedText> objective, List<FormattedText> hint, int needs, boolean grid) {
        int h = PAD + 10 + objective.size() * 11 + (hint.isEmpty() ? 0 : 3 + hint.size() * 9) + (needs > 0 ? NEED_ROW : 0)
                + (grid ? GRID_ROWS : 0) + 6 + 3 + 6 + 10 + PAD - 2;
        h = Math.max(h, PAD * 2 + ICON + 14);
        int[] at = place(g, WIDTH, h);
        return new int[] {at[0], at[1], h};
    }

    private static void tracker(GuiGraphics g, TutorialClient client, ClientboundTutorialStepPacket step, float holdProgress) {
        float textW = WIDTH - TEXT_X - PAD;
        Component objective = client.objective();
        Optional<Component> hint = client.hint();
        List<FormattedText> objectiveLines = TutorialPaint.wrap(objective, "ui", 9, textW, 3);
        List<FormattedText> hintLines = hint.map(h -> TutorialPaint.wrap(h, "body", 7.5f, textW, 3)).orElse(List.of());
        List<RecipeProgress.Need> needs = RecipeProgress.isRecipe(client.progress()) && Minecraft.getInstance().player != null
                ? RecipeProgress.of(client.progress(), Minecraft.getInstance().player) : List.of();
        List<ItemStack> grid = needs.isEmpty() ? List.of() : RecipeProgress.grid(client.progress(), Minecraft.getInstance().player);
        int[] box = trackerLayout(g, objectiveLines, hintLines, needs.size(), !grid.isEmpty());
        int x = box[0];
        int y = box[1];
        int h = box[2];
        long age = client.stepAgeMs();
        float enter = TutorialPaint.easeOut(age / 350f);
        float pulse = age > NUDGE_MS ? 0.5f + 0.5f * Mth.sin((float) (Util.getMillis() % 1600) / 1600f * Mth.TWO_PI) : 0;

        var pose = g.pose();
        pose.pushPose();
        pose.translate((1 - enter) * 24, 0, 0);
        g.fill(x - 1, y - 1, x + WIDTH + 1, y + h + 1, TitlePainter.lerp(TutorialPaint.RIM, TutorialPaint.HOT, pulse));
        g.fillGradient(x, y, x + WIDTH, y + h, 0xE8201722, 0xE8150F17);
        g.fill(x, y, x + WIDTH, y + 2, TutorialPaint.HOT);
        if (enter < 1) {
            g.fill(x, y, x + WIDTH, y + h, TitlePainter.alpha(0.35f * (1 - enter), 0xff8c2e));
        }

        TutorialPaint.hexPlate(g, x + PAD + ICON / 2f, y + PAD + 4 + ICON / 2f, ICON + 4, true, pulse);
        TutorialPaint.item(g, client.icon(), x + PAD + ICON / 2f, y + PAD + 4 + ICON / 2f, 16);
        if (client.icon().isEmpty()) {
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.step_number", step.step()), "strong", 11,
                    x + PAD + ICON / 2f, y + PAD + 4 + ICON / 2f - 5.5f, TutorialPaint.INK, TutorialPaint.Align.CENTER);
        }

        float ty = y + PAD;
        Component header = Component.translatable("gui.arffornia.tutorial.tracker.header", step.title(), step.step(), step.total());
        TutorialPaint.text(g, header, "label", 7, x + TEXT_X, ty, TutorialPaint.PEACH, TutorialPaint.Align.LEFT);
        ty += 10;
        ty += TutorialPaint.lines(g, objectiveLines, 9, 11, x + TEXT_X, ty, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        if (!client.progress().isEmpty() && !RecipeProgress.isRecipe(client.progress())) {
            Component progress = Component.translatable("gui.arffornia.tutorial.progress", client.progress());
            float pw = TutorialPaint.width(progress, "label", 7) + 8;
            TitlePainter.roundedBar(g, x + WIDTH - PAD - pw, y + PAD - 1, pw, 9, 0xFF3A2C3E);
            TutorialPaint.text(g, progress, "label", 7, x + WIDTH - PAD - pw / 2, y + PAD, TutorialPaint.TEAL, TutorialPaint.Align.CENTER);
        }
        if (!hintLines.isEmpty()) {
            ty += 3;
            ty += TutorialPaint.lines(g, hintLines, 7.5f, 9, x + TEXT_X, ty, TutorialPaint.MUTED, TutorialPaint.Align.LEFT);
        }
        if (!needs.isEmpty()) {
            ty += 3;
            needRow(g, needs, x + TEXT_X, ty);
            ty += NEED_ROW - 3;
        }
        if (!grid.isEmpty()) {
            ty += 2;
            recipeGrid(g, grid, x + TEXT_X, ty);
            ty += GRID_ROWS - 2;
        }
        ty = Math.max(ty, y + PAD + ICON + 6) + 5;
        segments(g, x + PAD, ty, WIDTH - 2 * PAD, step.step(), step.total());
        ty += 7;
        keysLine(g, x + PAD, ty, holdProgress);
        pose.popPose();
    }

    /** What the recipe still needs: each ingredient's icon and "have / need", teal once there is enough. */
    private static void needRow(GuiGraphics g, List<RecipeProgress.Need> needs, float x, float y) {
        float cx = x;
        for (RecipeProgress.Need need : needs) {
            TutorialPaint.item(g, need.icon(), cx + 6, y + 6, 12);
            Component count = Component.translatable("gui.arffornia.tutorial.need", need.have(), need.need());
            cx += 14 + TutorialPaint.text(g, count, "label", 7, cx + 14, y + 2, need.done() ? TutorialPaint.TEAL : TutorialPaint.PEACH,
                    TutorialPaint.Align.LEFT) + 6;
        }
    }

    /** The recipe's 3x3 pattern, so the player can lay it out without knowing it. */
    private static void recipeGrid(GuiGraphics g, List<ItemStack> grid, float x, float y) {
        for (int i = 0; i < grid.size(); i++) {
            float cx = x + (i % 3) * GRID_CELL;
            float cy = y + (i / 3) * GRID_CELL;
            TitlePainter.roundedBar(g, cx, cy, GRID_CELL - 1, GRID_CELL - 1, 0xFF3A2C3E);
            if (!grid.get(i).isEmpty()) {
                TutorialPaint.item(g, grid.get(i), cx + (GRID_CELL - 1) / 2f, cy + (GRID_CELL - 1) / 2f, 10);
            }
        }
    }

    private static void segments(GuiGraphics g, float x, float y, float w, int current, int total) {
        if (total <= 0) {
            return;
        }
        float gap = 2;
        float seg = (w - gap * (total - 1)) / total;
        for (int i = 0; i < total; i++) {
            int colour = i + 1 < current ? TutorialPaint.ORANGE : i + 1 == current ? TutorialPaint.PEACH : 0xFF3A2C3E;
            TitlePainter.roundedBar(g, x + i * (seg + gap), y, seg, 3, colour);
        }
    }

    private static void keysLine(GuiGraphics g, float x, float y, float holdProgress) {
        Component key = TutorialKeys.HINT.getTranslatedKeyMessage();
        float cap = TutorialPaint.keyCap(g, key, 6.5f, x, y, TutorialPaint.Align.LEFT);
        Component label = Component.translatable(holdProgress > 0 ? "gui.arffornia.tutorial.tracker.skipping" : "gui.arffornia.tutorial.tracker.keys");
        float labelEnd = x + cap + 4 + TutorialPaint.text(g, label, "body", 6.5f, x + cap + 4, y,
                holdProgress > 0 ? TutorialPaint.PEACH : TutorialPaint.FAINT, TutorialPaint.Align.LEFT);
        Component menu = TutorialKeys.MENU.getTranslatedKeyMessage();
        Component menuText = Component.translatable("gui.arffornia.tutorial.tracker.menu");
        float menuLabel = TutorialPaint.width(menuText, "body", 6.5f);
        float menuCap = TutorialPaint.width(menu, "label", 6.5f) + 6;
        float right = x + WIDTH - 2 * PAD;
        if (right - menuLabel - 4 - menuCap > labelEnd + 6) {
            TutorialPaint.text(g, menuText, "body", 6.5f, right, y, TutorialPaint.FAINT, TutorialPaint.Align.RIGHT);
            TutorialPaint.keyCap(g, menu, 6.5f, right - menuLabel - 4, y, TutorialPaint.Align.RIGHT);
        }
        if (holdProgress > 0) {
            TitlePainter.roundedBar(g, x, y + 8, cap * holdProgress, 1.5f, TutorialPaint.HOT);
        }
    }

    private static void compactTracker(GuiGraphics g, TutorialClient client, ClientboundTutorialStepPacket step, float holdProgress) {
        Component counter = Component.translatable("gui.arffornia.tutorial.tracker.counter", step.step(), step.total());
        float counterW = TutorialPaint.width(counter, "label", 7);
        List<FormattedText> line = TutorialPaint.wrap(client.objective(), "ui", 8.5f, WIDTH - 30 - counterW - 12, 1);
        int h = 20;
        int[] at = place(g, WIDTH, h);
        int x = at[0];
        int y = at[1];
        g.fill(x - 1, y - 1, x + WIDTH + 1, y + h + 1, TutorialPaint.RIM);
        g.fillGradient(x, y, x + WIDTH, y + h, 0xE8201722, 0xE8150F17);
        g.fill(x, y, x + 2, y + h, TutorialPaint.HOT);
        TutorialPaint.item(g, client.icon(), x + 13, y + h / 2f, 12);
        TutorialPaint.lines(g, line, 8.5f, 10, x + 24, y + 6, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        TutorialPaint.text(g, counter, "label", 7, x + WIDTH - 6, y + 7, TutorialPaint.PEACH, TutorialPaint.Align.RIGHT);
        if (holdProgress > 0) {
            g.fill(x, y + h - 2, x + (int) (WIDTH * holdProgress), y + h, TutorialPaint.HOT);
        }
    }

    private static void chip(GuiGraphics g) {
        Component label = Component.translatable("gui.arffornia.tutorial.chip");
        Component key = TutorialKeys.MENU.getTranslatedKeyMessage();
        float labelW = TutorialPaint.width(label, "ui", 8.5f);
        float keyW = TutorialPaint.width(key, "label", 6.5f) + 6;
        int w = (int) (22 + labelW + 6 + keyW + 16);
        int h = 18;
        int[] at = place(g, w, h);
        int x = at[0];
        int y = at[1];
        float breathe = 0.5f + 0.5f * Mth.sin((float) (Util.getMillis() % 3000) / 3000f * Mth.TWO_PI);
        TitlePainter.roundedBar(g, x - 1, y - 1, w + 2, h + 2, TitlePainter.lerp(TutorialPaint.RIM, TutorialPaint.HOT, 0.35f + 0.4f * breathe));
        TitlePainter.roundedBar(g, x, y, w, h, 0xF0201722);
        TutorialPaint.hexPlate(g, x + 10, y + h / 2f, 14, true, 0);
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), "strong", 7.5f, x + 10, y + h / 2f - 3.8f,
                TutorialPaint.INK, TutorialPaint.Align.CENTER);
        TutorialPaint.text(g, label, "ui", 8.5f, x + 22, y + 5, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        TutorialPaint.keyCap(g, key, 6.5f, x + 22 + labelW + 6, y + 6, TutorialPaint.Align.LEFT);
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.close_mark"), "strong", 7, x + w - 8, y + 5.5f,
                TutorialPaint.FAINT, TutorialPaint.Align.CENTER);
        chipBox = new float[] {x, y, w, h, x + w - 14};
        GuiLint.target("chip", x, y, w, h, "");
    }

    private static void queue(GuiGraphics g, TutorialClient client) {
        int position = client.queuePosition();
        Component title = Component.translatable(position <= 1 ? "gui.arffornia.tutorial.queue.next" : "gui.arffornia.tutorial.queue.title");
        Component detail = position <= 1 ? Component.translatable("gui.arffornia.tutorial.queue.preparing")
                : Component.translatable("gui.arffornia.tutorial.queue.position", position, client.queueMinutes());
        List<FormattedText> lines = TutorialPaint.wrap(detail, "body", 7.5f, WIDTH - 40, 2);
        int h = 16 + lines.size() * 9 + 6;
        int[] at = place(g, WIDTH, h);
        int x = at[0];
        int y = at[1];
        g.fill(x - 1, y - 1, x + WIDTH + 1, y + h + 1, TutorialPaint.RIM);
        g.fillGradient(x, y, x + WIDTH, y + h, 0xE8201722, 0xE8150F17);
        g.fill(x, y, x + WIDTH, y + 2, TutorialPaint.TEAL);
        float spin = (Util.getMillis() % 1200) / 1200f;
        for (int i = 0; i < 3; i++) {
            float k = (spin + i / 3f) % 1f;
            TitlePainter.disc(g, x + 10 + i * 6, y + h / 2f, 1.6f + 1.2f * Mth.sin(k * Mth.PI), TutorialPaint.TEAL, TutorialPaint.TEAL);
        }
        TutorialPaint.text(g, title, "ui", 8.5f, x + 32, y + 6, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, lines, 7.5f, 9, x + 32, y + 17, TutorialPaint.MUTED, TutorialPaint.Align.LEFT);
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
