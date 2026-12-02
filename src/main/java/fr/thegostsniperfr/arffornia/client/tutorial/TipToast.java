package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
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
    private static final int WIDTH = 220;
    private static final int TEXT_X = 34;
    private static final float SIZE = 8.5f;

    /** Tips on screen or waiting, for clicks. */
    private static final java.util.Set<TipToast> LIVE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final ItemStack icon;
    private final boolean notice;
    private final List<FormattedText> lines;
    private boolean closed;
    private boolean played;
    private float screenX = -1;
    private float screenY = -1;

    public TipToast(ItemStack icon, Component text, boolean notice) {
        this.icon = icon;
        this.notice = notice;
        this.lines = TutorialPaint.wrap(text, "body", SIZE, WIDTH - TEXT_X - 8, 3);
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
        return Math.max(32, 18 + lines.size() * 10 + (notice ? 0 : 2));
    }

    boolean contains(double mouseX, double mouseY) {
        return screenX >= 0 && mouseX >= screenX && mouseX < screenX + WIDTH && mouseY >= screenY && mouseY < screenY + height();
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        Vector3f corner = g.pose().last().pose().transformPosition(new Vector3f());
        screenX = corner.x();
        screenY = corner.y();
        int w = width();
        int h = height();
        g.fill(0, 0, w, h, notice ? TutorialPaint.RIM : TutorialPaint.HOT);
        g.fillGradient(1, 1, w - 1, h - 1, 0xF2241A27, 0xF2140E16);
        g.fill(1, 1, 3, h - 1, notice ? TutorialPaint.FAINT : TutorialPaint.HOT);
        TutorialPaint.hexPlate(g, 18, h / 2f, 24, !notice, 0);
        if (icon.isEmpty()) {
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), "strong", 12, 18, h / 2f - 6, TutorialPaint.INK, TutorialPaint.Align.CENTER);
        } else {
            g.renderItem(icon, 10, h / 2 - 8);
        }
        float y = 6;
        if (!notice) {
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.tip"), "label", 7.5f, TEXT_X, y, TutorialPaint.PEACH, TutorialPaint.Align.LEFT);
            y += 11;
        } else {
            y = (h - lines.size() * 10) / 2f + 1;
        }
        TutorialPaint.lines(g, lines, SIZE, 10, TEXT_X, y, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        long shown = (long) (DISPLAY_MS * toasts.getNotificationDisplayTimeMultiplier());
        float left = 1 - Math.min(1, timeSinceLastVisible / (float) shown);
        TitlePainter.roundedBar(g, 3, h - 2, (w - 4) * left, 1, 0x80FFB36B);
        if (!played && timeSinceLastVisible > 0) {
            played = true;
            toasts.getMinecraft().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, notice ? 0.9F : 1.4F, 0.8F));
        }
        if (closed || timeSinceLastVisible >= shown) {
            LIVE.remove(this);
            return Visibility.HIDE;
        }
        return Visibility.SHOW;
    }
}
