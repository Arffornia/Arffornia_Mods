package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.KeyText;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringUtil;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * "What now?" and "How do I...?" on one key: three things to do now, and under a question typed above them, its answers.
 * Every line opens what it talks about.
 */
public final class HelpScreen extends FitScreen {
    private static final int W = 340;
    private static final int H = 222;
    private static final int FIELD_H = 20;
    private static final int MAX_QUESTION = 60;
    private static final int ANSWER = 24;
    private static final int ANSWERS = 5;
    private static final int PAD = 12;
    private static final int HEAD = 78;
    private static final int ROW = 40;
    private static final int GAP = 4;
    private static final int BUTTON_H = 20;

    private List<NextStep> steps = List.of();
    private List<HelpSearch.Indexed> offline = List.of();
    private List<HelpSearch.Indexed> index = List.of();
    private List<HelpSearch.Entry> answers = List.of();
    private String question = "";
    private final long openedAt = Util.getMillis();

    public HelpScreen() {
        super(Component.translatable("gui.arffornia.next.title"));
    }

    public void update(List<NextStep> answer, Map<String, String> goalTitles) {
        steps = answer;
        index = Stream.concat(offline.stream(), HelpIndex.goals(goalTitles).stream()).toList();
        ask(question);
    }

    /** Types {@code text} in the question field, replacing what is there. */
    public void ask(String text) {
        question = text;
        answers = HelpSearch.find(text, index, ANSWERS);
    }

    @Override
    protected void init() {
        fitInit();
        if (offline.isEmpty()) {
            offline = HelpIndex.build();
            index = offline;
        }
        if (steps.isEmpty()) {
            TutorialClient.request(Request.NEXT_STEPS, "");
        }
    }

    @Override
    protected int naturalWidth() {
        return W + 16;
    }

    @Override
    protected int naturalHeight() {
        return H + 16;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), W, H);
    }

    private static Component showMe() {
        return Component.translatable("gui.arffornia.next.show_me");
    }

    private int rowY(int i) {
        return top() + HEAD + i * (ROW + GAP);
    }

    private int[] button(int i) {
        int w = BrandPaint.buttonWidth(showMe());
        return new int[] {left() + W - PAD - 8 - w, rowY(i) + (ROW - BUTTON_H) / 2, w, BUTTON_H};
    }

    private static boolean inside(double x, double y, int[] box) {
        return x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3];
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        BrandPaint.panel(g, x, y, W, H, BrandPaint.PANEL);
        field(g);
        if (!question.isBlank()) {
            answers(g, mouseX, mouseY);
            return;
        }
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, 14, x + PAD, y + 40, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        Component lead = steps.isEmpty() ? Component.translatable("gui.arffornia.next.loading")
                : Component.translatable("gui.arffornia.next.lead", KeyText.key(TutorialKeys.HELP.getName()));
        ArfKit.text(g, ArfKit.fit(lead, ArfKit.Font.BODY, BrandPaint.SIZE, W - 2 * PAD), ArfKit.Font.BODY, BrandPaint.SIZE, x + PAD, y + 59,
                BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        for (int i = 0; i < steps.size(); i++) {
            row(g, steps.get(i), i, mouseX, mouseY);
        }
    }

    private void field(GuiGraphics g) {
        int x = left() + PAD;
        int y = top() + 10;
        int w = W - 2 * PAD;
        ArfKit.framed(g, x, y, w, FIELD_H, 3, 3, 3, 3, question.isEmpty() ? BrandPaint.CONTROL_EDGE : BrandPaint.ACCENT, BrandPaint.WELL);
        Component text = question.isEmpty() ? Component.translatable("gui.arffornia.howto.placeholder") : Component.translatable("gui.arffornia.howto.as_typed", question);
        float shown = ArfKit.centredText(g, ArfKit.fit(text, ArfKit.Font.BODY, 10, w - 20), ArfKit.Font.BODY, 10, x + 8, y, FIELD_H,
                question.isEmpty() ? BrandPaint.DIM : BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        if ((Util.getMillis() - openedAt) / 500 % 2 == 0) {
            float caret = x + 8 + (question.isEmpty() ? 0 : shown + 1);
            g.fill((int) caret, y + 5, (int) caret + 1, y + FIELD_H - 5, BrandPaint.TEXT);
        }
    }

    private int[] answerBox(int i) {
        return new int[] {left() + PAD, top() + 58 + i * (ANSWER + GAP), W - 2 * PAD, ANSWER};
    }

    private void answers(GuiGraphics g, int mouseX, int mouseY) {
        int x = left() + PAD;
        Component lead = Component.translatable(answers.isEmpty() ? "gui.arffornia.howto.nothing" : "gui.arffornia.howto.title");
        ArfKit.text(g, lead, answers.isEmpty() ? ArfKit.Font.BODY : ArfKit.Font.DISPLAY, answers.isEmpty() ? BrandPaint.SIZE : 12, x, top() + 38,
                answers.isEmpty() ? BrandPaint.MUTED : BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        for (int i = 0; i < answers.size(); i++) {
            HelpSearch.Entry answer = answers.get(i);
            int[] box = answerBox(i);
            BrandPaint.row(g, box[0], box[1], box[2], box[3], i == 0, inside(mouseX, mouseY, box));
            Component kind = Component.translatable("gui.arffornia.howto.kind." + answer.kind().name().toLowerCase(Locale.ROOT));
            float kindW = ArfKit.width(kind, ArfKit.Font.LABEL, BrandPaint.SIZE);
            ArfKit.centredText(g, kind, ArfKit.Font.LABEL, BrandPaint.SIZE, box[0] + box[2] - 8, box[1], ANSWER, BrandPaint.MUTED, TutorialPaint.Align.RIGHT);
            ArfKit.centredText(g, ArfKit.fit(Component.translatable("gui.arffornia.howto.as_typed", answer.title()), ArfKit.Font.STRONG, 10, box[2] - kindW - 28), ArfKit.Font.STRONG, 10, box[0] + 8,
                    box[1], ANSWER, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        }
    }

    @Override
    public boolean charTyped(char typed, int modifiers) {
        if (StringUtil.isAllowedChatCharacter(typed) && question.length() < MAX_QUESTION) {
            ask(question + typed);
            return true;
        }
        return super.charTyped(typed, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !question.isEmpty()) {
            ask(question.substring(0, question.length() - 1));
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && !answers.isEmpty()) {
            open(answers.getFirst().show(), answers.getFirst().arg());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void open(NextStep.Show show, String arg) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        ShowMe.open(show, arg);
    }

    private void row(GuiGraphics g, NextStep step, int i, int mouseX, int mouseY) {
        int x = left() + PAD;
        int y = rowY(i);
        int[] b = button(i);
        BrandPaint.row(g, x, y, W - 2 * PAD, ROW, i == 0, false);
        BrandPaint.tile(g, x + 8, y + (ROW - 24) / 2f, 24, i == 0, step.icon());
        int textX = x + 40;
        int textW = b[0] - 8 - textX;
        List<FormattedText> name = ArfKit.wrap(KeyText.expand(step.title()), ArfKit.Font.DISPLAY, 10, textW, 2);
        List<FormattedText> why = ArfKit.wrap(step.why(), ArfKit.Font.BODY, BrandPaint.SIZE, textW, 3 - name.size());
        float textY = y + (ROW - 2 - name.size() * 10 - why.size() * 10) / 2f;
        TutorialPaint.lines(g, name, 10, 10, textX, textY, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, why, BrandPaint.SIZE, 10, textX, textY + 2 + name.size() * 10, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        BrandPaint.button(g, b[0], b[1], b[2], b[3], showMe(), i == 0, inside(mouseX, mouseY, b), true);
    }

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        if (!question.isBlank()) {
            for (int i = 0; button == 0 && i < answers.size(); i++) {
                if (inside(mouseX, mouseY, answerBox(i))) {
                    open(answers.get(i).show(), answers.get(i).arg());
                    return true;
                }
            }
            return super.fitClicked(mouseX, mouseY, button);
        }
        for (int i = 0; button == 0 && i < steps.size(); i++) {
            if (inside(mouseX, mouseY, new int[] {left() + PAD, rowY(i), W - 2 * PAD, ROW})) {
                open(steps.get(i).show(), steps.get(i).arg());
                return true;
            }
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
