package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.achievement.AchievementToasts;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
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
 * A field guide tip (spec 023): an icon and one or two lines, shown at least 12 s and kept in the tips log. While a
 * screen frees the mouse, a click on it closes it. A notice uses the same card with a quieter edge.
 */
public final class TipToast implements Toast {
    public static final long DISPLAY_MS = 8000;
    /** A tip says what to do next: it comes after the news of the moment and stays longer than any of them. */
    static final long TIP_DISPLAY_MS = 12_000;
    /** A tip is an aside: small enough to read around (owner, 2026-12-23). */
    static final int MAX_WIDTH = 172;
    private static final float SIZE = BrandPaint.SIZE;
    private static final int TILE = 14;
    private static final int PAD = 5;
    private static final int TEXT_X = PAD + TILE + 5;
    private static final int LINE = 10;
    private static final int TIP_EDGE = 0xFF2E6D6A;

    /** Tips on screen or waiting, for clicks. */
    private static final java.util.Set<TipToast> LIVE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final ItemStack icon;
    private final boolean notice;
    private final Component text;
    private List<FormattedText> lines = List.of();
    private int linesWidth = -1;
    private boolean closed;
    private boolean played;
    private float screenX = -1;
    private float screenY = -1;
    /** Time actually on screen: a toast waiting for a screen to close (no room beside its controls) is not shown. */
    private long shownMs;
    private long lastFrameMs = -1;
    private boolean expired;

    public TipToast(ItemStack icon, Component text, boolean notice) {
        this.icon = icon;
        this.notice = notice;
        this.text = text;
        LIVE.add(this);
    }

    /** Whether the player can read {@code message} on a toast now. */
    public static boolean shows(String message) {
        return LIVE.stream().anyMatch(toast -> toast.screenX >= 0 && !toast.expired && toast.text.getString().equals(message));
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
        return Math.min(MAX_WIDTH, TutorialHud.stackWidth(Minecraft.getInstance().getWindow().getGuiScaledWidth()));
    }

    private List<FormattedText> lines() {
        int w = width();
        if (w != linesWidth) {
            linesWidth = w;
            lines = ArfKit.wrap(text, ArfKit.Font.BODY, SIZE, w - TEXT_X - PAD, 8);
        }
        return lines;
    }

    @Override
    public int height() {
        return height(lines().size());
    }

    static int height(int lines) {
        return Math.max(TILE, lines * LINE) + 2 * PAD + 1;
    }

    boolean contains(double mouseX, double mouseY) {
        return screenX >= 0 && mouseX >= screenX && mouseX < screenX + width() && mouseY >= screenY && mouseY < screenY + height();
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        int w = width();
        int h = height();
        long now = Util.getMillis();
        // Over the menu or the film the tip waits, its time stopped, until they close.
        boolean placed = Minecraft.getInstance().screen instanceof TutorialMenuScreen || TutorialCamera.active() ? ToastClearance.held(g)
                : waitsForNews() ? ToastClearance.held(g) : ToastClearance.place(g, w, h);
        if (placed && !expired && lastFrameMs >= 0) {
            shownMs += now - lastFrameMs;
        }
        lastFrameMs = now;
        if (!placed) {
            screenX = -1;
            return expired || closed ? expire() : Visibility.SHOW;
        }
        if (!expired) {
            Vector3f corner = g.pose().last().pose().transformPosition(new Vector3f());
            screenX = corner.x();
            screenY = corner.y();
        }
        List<FormattedText> lines = lines();
        BrandPaint.cutBox(g, 0, 0, w, h, 5, 0xE0291F2D);
        BrandPaint.cutEdge(g, 0, 0, w, h, 5, notice ? BrandPaint.EDGE : TIP_EDGE);
        GuiLint.box(g, "panel", 0, 0, w, h, BrandPaint.EDGE, 0, "", false);
        BrandPaint.tile(g, PAD, PAD, TILE, false, icon);
        if (icon.isEmpty()) {
            ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, SIZE, PAD + TILE / 2f, PAD, TILE, BrandPaint.TEXT,
                    TutorialPaint.Align.CENTER);
        }
        TutorialPaint.lines(g, lines, SIZE, LINE, TEXT_X, (h - 1 - lines.size() * LINE) / 2f, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        long shown = (long) ((notice ? DISPLAY_MS : TIP_DISPLAY_MS) * toasts.getNotificationDisplayTimeMultiplier());
        float left = Math.clamp(1 - shownMs / (float) shown, 0, 1);
        g.fill(0, h - 2, (int) ((w - 5) * left), h, notice ? BrandPaint.MUTED : BrandPaint.TEAL);
        if (!played && !expired && shownMs > 0) {
            played = true;
            toasts.getMinecraft().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, notice ? 0.9F : 1.4F, 0.8F));
        }
        if (expired || closed || shownMs >= shown) {
            return expire();
        }
        return Visibility.SHOW;
    }

    private boolean waitsForNews() {
        return !notice && shownMs == 0 && AchievementToasts.isBusy();
    }

    /** Once hidden, never shown again (a SHOW would stop vanilla's slide-out); it is still drawn while sliding out. */
    private Visibility expire() {
        expired = true;
        screenX = -1;
        LIVE.remove(this);
        return Visibility.HIDE;
    }
}
