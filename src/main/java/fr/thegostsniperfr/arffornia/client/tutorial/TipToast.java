package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import java.util.List;

/**
 * A field guide tip (spec 023): an icon and one or two lines, shown at least 8 s and kept in the tips log. While a
 * screen frees the mouse, a click on it closes it. A notice uses the same card without the "Tip" header.
 */
public final class TipToast implements Toast {
    public static final long DISPLAY_MS = 8000;
    private static final int WIDTH = 224;
    private static final int TEXT_X = 40;
    private static final int LINE = 12;

    /** Tips on screen or waiting, for clicks. */
    private static final java.util.Set<TipToast> LIVE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final ItemStack icon;
    private final boolean notice;
    private final List<FormattedText> lines;
    private boolean closed;
    private boolean played;
    private float screenX = -1;
    private float screenY = -1;
    /** Time spent waiting for a screen to close (no room beside its controls): it does not count as shown. */
    private long heldMs;
    private long lastFrameMs = -1;

    public TipToast(ItemStack icon, Component text, boolean notice) {
        this.icon = icon;
        this.notice = notice;
        this.lines = ArfKit.wrap(text, ArfKit.Font.BODY, ArfKit.BODY, WIDTH - TEXT_X - ArfKit.PAD, 4);
        LIVE.add(this);
    }

    /** Closes the tip under the mouse, if any. */
    static boolean click(double mouseX, double mouseY) {
        for (TipToast toast : java.util.List.copyOf(LIVE)) {
            if (toast.contains(mouseX, mouseY)) {
                toast.closed = true;
                LIVE.remove(toast);
                return true;
            }
        }
        return false;
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return Math.max(32, ArfKit.snap(ArfKit.PAD + (notice ? 0 : 12) + lines.size() * LINE + ArfKit.PAD));
    }

    boolean contains(double mouseX, double mouseY) {
        return screenX >= 0 && mouseX >= screenX && mouseX < screenX + WIDTH && mouseY >= screenY && mouseY < screenY + height();
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        int w = width();
        int h = height();
        long now = Util.getMillis();
        boolean placed = ToastClearance.place(g, w, h);
        if (!placed && lastFrameMs >= 0) {
            heldMs += now - lastFrameMs;
        }
        lastFrameMs = now;
        if (!placed) {
            screenX = -1;
            return closed ? Visibility.HIDE : Visibility.SHOW;
        }
        long shownMs = timeSinceLastVisible - heldMs;
        Vector3f corner = g.pose().last().pose().transformPosition(new Vector3f());
        screenX = corner.x();
        screenY = corner.y();
        GuiLint.box(g, "toast", 0, 0, w, h, 0, 0, "", false);
        ArfKit.panel(g, 0, 0, w, h);
        g.fill(0, ArfKit.CUT, 2, h - ArfKit.CUT, notice ? ArfKit.CONTROL_BORDER : ArfTokens.ACCENT);
        TutorialPaint.hexPlate(g, 20, h / 2f, 28, !notice, 0);
        if (icon.isEmpty()) {
            ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.TITLE, 20, h / 2f - 6, ArfTokens.TEXT,
                    TutorialPaint.Align.CENTER);
        } else {
            g.renderItem(icon, 12, h / 2 - 8);
        }
        float y = ArfKit.PAD;
        if (!notice) {
            ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.tip"), ArfKit.Font.LABEL, ArfKit.CAPTION, TEXT_X, y, ArfTokens.ACCENT_TEXT,
                    TutorialPaint.Align.LEFT);
            y += 12;
        } else {
            y = (h - lines.size() * LINE) / 2f;
        }
        ArfKit.lines(g, lines, ArfKit.BODY, LINE, TEXT_X, y, ArfTokens.TEXT);
        long shown = (long) (DISPLAY_MS * toasts.getNotificationDisplayTimeMultiplier());
        float left = 1 - Math.min(1, shownMs / (float) shown);
        g.fill(ArfKit.CUT, h - 2, ArfKit.CUT + (int) ((w - 2 * ArfKit.CUT) * left), h - 1, ArfTokens.ACCENT);
        if (!played && shownMs > 0) {
            played = true;
            toasts.getMinecraft().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, notice ? 0.9F : 1.4F, 0.8F));
        }
        if (closed || shownMs >= shown) {
            LIVE.remove(this);
            return Visibility.HIDE;
        }
        return Visibility.SHOW;
    }
}
