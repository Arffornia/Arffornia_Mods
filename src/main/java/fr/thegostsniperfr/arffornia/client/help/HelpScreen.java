package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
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
    private static final int SHOWN = 3;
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

    private static Component label(Row row) {
        return Component.translatable(row.isFollowed() ? "gui.arffornia.next.read_again" : "gui.arffornia.next.show_me");
    }

    private static Component drop() {
        return Component.translatable("gui.arffornia.next.drop");
    }

    private int rowY(int i) {
        return top() + HEAD + i * (ROW + GAP);
    }

    private int[] button(int i, Row row) {
        int w = BrandPaint.buttonWidth(label(row));
        return new int[] {left() + W - PAD - 8 - w, rowY(i) + (ROW - BUTTON_H) / 2, w, BUTTON_H};
    }

    private int[] dropButton(int i, Row row) {
        int w = BrandPaint.buttonWidth(drop());
        return new int[] {button(i, row)[0] - 4 - w, rowY(i) + (ROW - BUTTON_H) / 2, w, BUTTON_H};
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
                : Component.translatable("gui.arffornia.next.lead", KeyText.key(TutorialKeys.HELP.getName()), KeyText.key(TutorialKeys.MENU.getName()));
        ArfKit.text(g, ArfKit.fit(lead, ArfKit.Font.BODY, BrandPaint.SIZE, W - 2 * PAD), ArfKit.Font.BODY, BrandPaint.SIZE, x + PAD, y + 59,
                BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        List<Row> rows = rows();
        for (int i = 0; i < rows.size(); i++) {
            row(g, rows.get(i), i, mouseX, mouseY);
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
            open(answers.getFirst());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void open(HelpSearch.Entry answer) {
        open(Component.translatable("gui.arffornia.howto.as_typed", answer.title()), HelpIndex.how(answer), answer.show(), answer.arg());
    }

    /** Opens it and, when it leaves something to do, keeps it on the goal line for when its page is closed. */
    private void open(Component name, @Nullable Component how, NextStep.Show show, String arg) {
        click();
        // The item a goal waits for is on the goal line already, with a count that stays right.
        boolean isOnGoalLine = show == NextStep.Show.RECIPE && TutorialHud.isGoalWaitingFor(arg);
        if (isOnGoalLine) {
            Followed.follow(null);
        } else if (Followed.isToBeDone(show, arg)) {
            Followed.follow(Followed.picked(name, how, show, arg));
        }
        ShowMe.open(show, arg);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** What the player picked earlier comes first; the ideas of the moment follow, without a second line for it. */
    private List<Row> rows() {
        Followed followed = Followed.current();
        Stream<Row> ideas = steps.stream().filter(step -> followed == null || !followed.isSameAs(step.title(), step.show(), step.arg()))
                .map(step -> new Row(step.icon(), step.title(), step.why(), step.show(), step.arg(), false));
        Stream<Row> picked = followed == null ? Stream.empty() : Stream.of(new Row(new ItemStack(Items.WRITABLE_BOOK), followed.title(),
                followed.how() == null ? Component.translatable("gui.arffornia.next.followed.why") : KeyText.expand(followed.how()), followed.show(), followed.arg(), true));
        return Stream.concat(picked, ideas).limit(SHOWN).toList();
    }

    private record Row(ItemStack icon, Component title, Component why, NextStep.Show show, String arg, boolean isFollowed) {
    }

    private void row(GuiGraphics g, Row step, int i, int mouseX, int mouseY) {
        int x = left() + PAD;
        int y = rowY(i);
        int[] b = button(i, step);
        int[] d = dropButton(i, step);
        BrandPaint.row(g, x, y, W - 2 * PAD, ROW, i == 0, false);
        BrandPaint.tile(g, x + 8, y + (ROW - 24) / 2f, 24, i == 0, step.icon());
        int textX = x + 40;
        int textW = (step.isFollowed() ? d[0] : b[0]) - 8 - textX;
        List<FormattedText> name = ArfKit.wrap(KeyText.expand(step.title()), ArfKit.Font.DISPLAY, 10, textW, 2);
        boolean isTooLong = TutorialPaint.wrap(KeyText.expand(step.why()), "body", BrandPaint.SIZE, textW, 9).size() > 3 - name.size();
        List<FormattedText> why = ArfKit.wrap(step.isFollowed() && isTooLong ? Component.translatable("gui.arffornia.next.followed.why") : KeyText.expand(step.why()), ArfKit.Font.BODY, BrandPaint.SIZE,
                textW, 3 - name.size());
        float textY = y + (ROW - 2 - name.size() * 10 - why.size() * 10) / 2f;
        TutorialPaint.lines(g, name, 10, 10, textX, textY, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, why, BrandPaint.SIZE, 10, textX, textY + 2 + name.size() * 10, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        BrandPaint.button(g, b[0], b[1], b[2], b[3], label(step), i == 0, inside(mouseX, mouseY, b), true);
        if (step.isFollowed()) {
            BrandPaint.button(g, d[0], d[1], d[2], d[3], drop(), false, inside(mouseX, mouseY, d), true);
        }
    }

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        if (!question.isBlank()) {
            for (int i = 0; button == 0 && i < answers.size(); i++) {
                if (inside(mouseX, mouseY, answerBox(i))) {
                    open(answers.get(i));
                    return true;
                }
            }
            return super.fitClicked(mouseX, mouseY, button);
        }
        List<Row> rows = rows();
        for (int i = 0; button == 0 && i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.isFollowed() && inside(mouseX, mouseY, dropButton(i, row))) {
                click();
                Followed.follow(null);
                return true;
            }
            if (inside(mouseX, mouseY, new int[] {left() + PAD, rowY(i), W - 2 * PAD, ROW})) {
                open(row.title(), row.isFollowed() ? Followed.current().how() : row.show() == NextStep.Show.PATHS ? null : row.why(), row.show(), row.arg());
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
