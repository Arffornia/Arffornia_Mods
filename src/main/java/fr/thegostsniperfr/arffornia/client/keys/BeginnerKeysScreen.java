package fr.thegostsniperfr.arffornia.client.keys;

import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/**
 * The keys to know, with what each is for and the player's own binding. Opens by itself on join while one of them is
 * not set, since a tutorial line that names it would be a dead end.
 */
public final class BeginnerKeysScreen extends FitScreen {
    private static final int W = 330;
    private static final int ROW = 24;
    private static final int GAP = 3;
    private static final int PAD = 12;
    private static final int HEAD = 46;
    private static final int BUTTON_H = 20;

    private List<KeyMapping> keys = List.of();
    /** The pack's key for one of them already does something else: only the player can choose. */
    private boolean taken;

    public BeginnerKeysScreen() {
        super(Component.translatable("gui.arffornia.keys.title"));
    }

    @Override
    protected void init() {
        keys = BeginnerKeys.present();
        fitInit();
    }

    @Override
    protected int naturalWidth() {
        return W + 16;
    }

    @Override
    protected int naturalHeight() {
        return panelH() + 16;
    }

    private int panelH() {
        return HEAD + keys.size() * (ROW + GAP) + 6 + BUTTON_H + PAD;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - panelH()) / 2;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), W, panelH());
    }

    private static boolean missing() {
        return !BeginnerKeys.unset().isEmpty();
    }

    private Component primary() {
        return Component.translatable(missing() && !taken ? "gui.arffornia.keys.fix" : "gui.arffornia.keys.done");
    }

    private static Component secondary() {
        return Component.translatable("gui.arffornia.keys.change");
    }

    private int buttonY() {
        return top() + panelH() - PAD - BUTTON_H;
    }

    private int[] primaryBox() {
        int w = BrandPaint.buttonWidth(primary());
        return new int[] {left() + W - PAD - w, buttonY(), w, BUTTON_H};
    }

    private int[] secondaryBox() {
        return new int[] {left() + PAD, buttonY(), BrandPaint.buttonWidth(secondary()), BUTTON_H};
    }

    private static Component decline() {
        return Component.translatable("gui.arffornia.keys.decline");
    }

    private int[] declineBox() {
        int[] change = secondaryBox();
        return new int[] {change[0] + change[2] + 6, buttonY(), BrandPaint.buttonWidth(decline()), BUTTON_H};
    }

    private static boolean inside(double x, double y, int[] box) {
        return x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3];
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        BrandPaint.panel(g, x, y, W, panelH(), BrandPaint.PANEL);
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, 14, x + PAD, y + 10, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        Component lead = Component.translatable(missing() ? taken ? "gui.arffornia.keys.lead_taken" : "gui.arffornia.keys.lead_missing" : "gui.arffornia.keys.lead");
        ArfKit.text(g, ArfKit.fit(lead, ArfKit.Font.BODY, BrandPaint.SIZE, W - 2 * PAD), ArfKit.Font.BODY, BrandPaint.SIZE, x + PAD, y + 29,
                BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        int rowY = y + HEAD;
        for (KeyMapping key : keys) {
            BrandPaint.row(g, x + PAD, rowY, W - 2 * PAD, ROW, key.isUnbound(), false);
            Component binding = key.isUnbound() ? Component.translatable("gui.arffornia.keys.unset") : key.getTranslatedKeyMessage();
            int cap = BrandPaint.kbdWidth(binding);
            BrandPaint.kbd(g, binding, x + W - PAD - 7 - cap, rowY + (ROW - 13) / 2, key.isUnbound() ? BrandPaint.ACCENT : BrandPaint.TEXT);
            Component use = Component.translatable("gui.arffornia.keys." + key.getName() + ".use");
            ArfKit.centredText(g, ArfKit.fit(use, ArfKit.Font.LABEL, BrandPaint.SIZE, W - 2 * PAD - cap - 24), ArfKit.Font.LABEL, BrandPaint.SIZE,
                    x + PAD + 8, rowY, ROW, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
            rowY += ROW + GAP;
        }
        int[] p = primaryBox();
        int[] s = secondaryBox();
        BrandPaint.button(g, p[0], p[1], p[2], p[3], primary(), true, inside(mouseX, mouseY, p), true);
        BrandPaint.button(g, s[0], s[1], s[2], s[3], secondary(), false, inside(mouseX, mouseY, s), true);
        if (missing()) {
            int[] d = declineBox();
            BrandPaint.button(g, d[0], d[1], d[2], d[3], decline(), false, inside(mouseX, mouseY, d), true);
        }
    }

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && inside(mouseX, mouseY, primaryBox())) {
            click();
            if (missing() && !taken) {
                taken = !BeginnerKeys.setMissing();
            } else {
                onClose();
            }
            return true;
        }
        if (button == 0 && missing() && inside(mouseX, mouseY, declineBox())) {
            click();
            ClientConfig.KEY_ALERT.set(false);
            ClientConfig.KEY_ALERT.save();
            onClose();
            return true;
        }
        if (button == 0 && inside(mouseX, mouseY, secondaryBox())) {
            click();
            minecraft.setScreen(new KeyBindsScreen(this, minecraft.options));
            return true;
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
