package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.KeyText;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.lesson.Lesson;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Optional;

/** A {@link Lesson} in the frame of the machine sheet: its live scene, and beside it the steps, the current one open. */
public final class LessonScreen extends FitScreen {
    private static final int MAX_W = 580;
    private static final int MAX_H = 330;
    private static final int WIDE = 500;
    private static final int TALL = 250;
    private static final int NATURAL_W = 427;
    private static final int NATURAL_H = 240;
    private static final int GAP = 6;
    private static final int HEAD = 27;
    private static final int FOOT = 25;
    private static final int SHORT_FOOT = 21;
    private static final int ROW = 17;
    private static final int LINE = 10;
    private static final int KEYS = 18;
    private static final int INDENT = 18;
    private static final int MOST_LINES = 6;
    private static final int VIEW_FILL = 0xFF17101A;
    private static final int VIEW_EDGE = 0xFF57465C;
    private static final float HINT_H = 18;
    private static final float DEGREES_RIGHT = 0.35F;
    private static final float DEGREES_UP = 0.3F;
    private static final float ZOOM_STEP = 1.12F;
    private static final float KEY_STEP = 20;
    private static final Component CLOSE = Component.translatable("gui.arffornia.guide.close");

    private final String page;
    private final Lesson lesson;
    private final LessonView view;
    private int current;
    private boolean hasTurned;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    private LessonScreen(String page, Lesson lesson) {
        super(words(lesson.title()));
        this.page = page;
        this.lesson = lesson;
        view = new LessonView(lesson);
    }

    /** Opens the lesson {@code page} names. Returns whether there is one in this pack. */
    public static boolean open(String page) {
        Optional<Lesson> lesson = Lessons.of(page);
        lesson.ifPresent(found -> Minecraft.getInstance().setScreen(new LessonScreen(page, found)));
        return lesson.isPresent();
    }

    /** Opens a step for a picture, its scene already still. */
    public static boolean openForTests(String page, int step) {
        if (!open(page) || !(Minecraft.getInstance().screen instanceof LessonScreen screen)) {
            return false;
        }
        screen.show(step);
        screen.view.settle();
        return true;
    }

    private static Component words(Lesson.Text text) {
        return KeyText.expand(WebsiteText.of(text.in(Minecraft.getInstance().options.languageCode)));
    }

    private Lesson.Step step() {
        return lesson.steps().get(current);
    }

    void show(int step) {
        current = step;
        view.show(step);
        // every step has the same controls in the same order
        int focused = minecraft.getLastInputType().isKeyboard() ? children().indexOf(getFocused()) : -1;
        rebuildWidgets();
        if (focused >= 0) {
            setFocused(children().get(focused));
        }
    }

    LessonView view() {
        return view;
    }

    @Override
    public void tick() {
        super.tick();
        // the files were read again: the page may have changed, or be gone
        Optional<Lesson> now = Lessons.of(page);
        if (now.isEmpty()) {
            onClose();
        } else if (now.get() != lesson) {
            int step = Math.min(current, now.get().steps().size() - 1);
            LessonScreen fresh = new LessonScreen(page, now.get());
            minecraft.setScreen(fresh);
            fresh.show(step);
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

    private int sideWidth() {
        return panelW >= WIDE ? 190 : 165;
    }

    private int sideX() {
        return panelX + panelW - GAP - sideWidth();
    }

    private int foot() {
        return panelH > TALL ? FOOT : SHORT_FOOT;
    }

    private static int closeWidth() {
        return ArfPlate.buttonWidth(CLOSE);
    }

    @Override
    protected void init() {
        fitInit();
        panelW = Math.min(width - 12, MAX_W);
        panelH = Math.min(height - 10, MAX_H);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        addRenderableWidget(new SheetButton(panelX + panelW - GAP - closeWidth(), panelY + 5, closeWidth(), 18, CLOSE,
                (g, button, isLit) -> ArfPlate.button(g, button.getX(), button.getY(), button.getWidth(), button.getHeight(), CLOSE, false, isLit), this::onClose));
        addRenderableWidget(new ViewArea());
        int y = panelY + HEAD;
        // measured at the scale the lines are drawn at, or a small window can wrap one line more than the box holds
        FitScale.enter(fitScale());
        try {
            for (int i = 0; i < lesson.steps().size(); i++) {
                y += addStep(i, y) + 3;
            }
        } finally {
            FitScale.exit();
        }
        boolean isLast = current == lesson.steps().size() - 1;
        Component next = Component.translatable(isLast ? "gui.arffornia.lesson.again" : "gui.arffornia.lesson.next");
        addRenderableWidget(new SheetButton(sideX(), panelY + panelH - GAP - foot() + 1, sideWidth(), foot() - 1, next,
                (g, button, isLit) -> ArfPlate.button(g, button.getX(), button.getY(), button.getWidth(), button.getHeight(), next, true, isLit),
                () -> show((current + 1) % lesson.steps().size())));
    }

    private int textWidth() {
        return sideWidth() - INDENT - 6;
    }

    /** Wrapped again at each draw: the lines carry the font of the scale they are wrapped at. */
    private List<FormattedText> lines(Lesson.Text text) {
        return ArfKit.wrap(words(text), ArfKit.Font.TEXT, ArfKit.CAPTION, textWidth(), MOST_LINES);
    }

    private int addStep(int index, int y) {
        Lesson.Step step = lesson.steps().get(index);
        boolean isOpen = index == current;
        int height = ROW + (isOpen ? LINE * lines(step.text()).size() + (step.keys().isPresent() ? KEYS : 0)
                + step.after().map(after -> 2 + LINE * lines(after).size()).orElse(0) + 5 : 0);
        Component name = isOpen ? CommonComponents.joinForNarration(words(step.title()), words(step.text())) : words(step.title());
        addRenderableWidget(new SheetButton(sideX(), y, sideWidth(), height, name, (g, button, isLit) -> face(g, button, index, isOpen, isLit), () -> show(index)));
        return height;
    }

    private void face(GuiGraphics g, SheetButton button, int index, boolean isOpen, boolean isLit) {
        Lesson.Step step = lesson.steps().get(index);
        int x = button.getX(), y = button.getY();
        if (isOpen) {
            ArfPlate.box(g, x, y, button.getWidth(), button.getHeight(), 0xFF8F7D94, 0xFF2B2030);
        } else {
            g.fill(x, y, x + button.getWidth(), y + button.getHeight(), isLit ? MachineSheetScreen.ROW_LIT : MachineSheetScreen.ROW_FILL);
        }
        Component number = Component.translatable("gui.arffornia.howto.as_typed", index + 1);
        ArfKit.centredText(g, number, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + INDENT / 2F, y, ROW, isOpen ? ArfPlate.GAUGE : MachineSheetScreen.QUIET, TutorialPaint.Align.CENTER);
        ArfKit.centredText(g, words(step.title()), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + INDENT, y, ROW, isOpen || isLit ? ArfPlate.TITLE : MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
        if (!isOpen) {
            return;
        }
        float at = paragraph(g, step.text(), x + INDENT, y + ROW, ArfPlate.TEXT);
        if (step.keys().isPresent()) {
            ArfKit.centredText(g, KeyText.expand(WebsiteText.of(step.keys().get())), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + INDENT, at, KEYS, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
            at += KEYS;
        }
        if (step.after().isPresent()) {
            paragraph(g, step.after().get(), x + INDENT, at + 2, MachineSheetScreen.QUIET);
        }
    }

    private float paragraph(GuiGraphics g, Lesson.Text text, float x, float y, int colour) {
        List<FormattedText> lines = lines(text);
        TutorialPaint.lines(g, lines, ArfKit.CAPTION, LINE, x, y, colour, TutorialPaint.Align.LEFT);
        return y + LINE * lines.size();
    }

    // ------------------------------------------------------------------ drawing and keys

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ArfPlate.plate(g, panelX, panelY, panelW, panelH, 6, ArfPlate.EDGE);
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, ArfKit.DISPLAY, panelX + GAP + 2, panelY + 7, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        int step = key - GLFW.GLFW_KEY_1;
        if (step >= 0 && step < lesson.steps().size()) {
            show(step);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** The scene: drag to turn, scroll to zoom. */
    private final class ViewArea extends AbstractWidget implements GuiLint.Surface {
        private ViewArea() {
            super(panelX + GAP, panelY + HEAD, sideX() - 2 * GAP - panelX, panelH - HEAD - GAP, Component.translatable("gui.arffornia.guide.turn"));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            ArfPlate.box(g, getX(), getY(), width, height, VIEW_EDGE, VIEW_FILL);
            g.pose().pushPose();
            g.pose().translate(getX(), getY(), 0);
            view.draw(g, width, height);
            LessonNotes.draw(g, step().notes(), note -> words(note.text()), view, width, height, HINT_H);
            g.pose().popPose();
            if (!hasTurned) {
                ArfKit.text(g, getMessage(), ArfKit.Font.TEXT, ArfKit.CAPTION, getX() + 8, getY() + 5, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
            }
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            hasTurned = true;
            view.turn((float) dragX * DEGREES_RIGHT, (float) dragY * DEGREES_UP);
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
        public void playDownSound(@Nullable SoundManager sounds) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
