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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** "What now?": three things to do, each with a button that opens the recipe, the page or the way. */
public final class HelpScreen extends FitScreen {
    private static final int W = 340;
    private static final int H = 190;
    private static final int PAD = 12;
    private static final int HEAD = 46;
    private static final int ROW = 40;
    private static final int GAP = 4;
    private static final int BUTTON_H = 20;

    private List<NextStep> steps = List.of();

    public HelpScreen() {
        super(Component.translatable("gui.arffornia.next.title"));
    }

    public void update(List<NextStep> answer) {
        steps = answer;
    }

    @Override
    protected void init() {
        fitInit();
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
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, 14, x + PAD, y + 10, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        Component lead = steps.isEmpty() ? Component.translatable("gui.arffornia.next.loading")
                : Component.translatable("gui.arffornia.next.lead", KeyText.key(TutorialKeys.HELP.getName()));
        ArfKit.text(g, ArfKit.fit(lead, ArfKit.Font.BODY, BrandPaint.SIZE, W - 2 * PAD), ArfKit.Font.BODY, BrandPaint.SIZE, x + PAD, y + 29,
                BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        for (int i = 0; i < steps.size(); i++) {
            row(g, steps.get(i), i, mouseX, mouseY);
        }
    }

    private void row(GuiGraphics g, NextStep step, int i, int mouseX, int mouseY) {
        int x = left() + PAD;
        int y = rowY(i);
        int[] b = button(i);
        BrandPaint.row(g, x, y, W - 2 * PAD, ROW, i == 0, false);
        BrandPaint.tile(g, x + 8, y + (ROW - 24) / 2f, 24, i == 0, step.icon());
        int textX = x + 40;
        int textW = b[0] - 8 - textX;
        List<FormattedText> why = ArfKit.wrap(step.why(), ArfKit.Font.BODY, BrandPaint.SIZE, textW, 2);
        float textY = y + (ROW - 12 - why.size() * 10) / 2f;
        ArfKit.text(g, ArfKit.fit(KeyText.expand(step.title()), ArfKit.Font.DISPLAY, 10, textW), ArfKit.Font.DISPLAY, 10, textX, textY, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, why, BrandPaint.SIZE, 10, textX, textY + 12, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        BrandPaint.button(g, b[0], b[1], b[2], b[3], showMe(), i == 0, inside(mouseX, mouseY, b), true);
    }

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        for (int i = 0; button == 0 && i < steps.size(); i++) {
            if (inside(mouseX, mouseY, new int[] {left() + PAD, rowY(i), W - 2 * PAD, ROW})) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                ShowMe.open(steps.get(i).show(), steps.get(i).arg());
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
