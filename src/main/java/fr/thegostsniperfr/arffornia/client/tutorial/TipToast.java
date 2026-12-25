package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.achievement.AchievementToasts;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import java.util.List;
import java.util.Optional;

/**
 * A field guide tip (spec 023): an icon and one or two lines, shown at least 12 s and kept in the tips log. While a
 * screen frees the mouse, a click on it closes it. A notice uses the same card with a quieter edge. A tip on the basics
 * of modpacks also carries a way to switch its whole category off, for a player who knows them.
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
    private static final int KEY_H = 13;
    private static final long DRAWN_MS = 250;

    /** Tips on screen or waiting, for clicks. */
    private static final java.util.Set<TipToast> LIVE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final ItemStack icon;
    private final boolean notice;
    private final Component text;
    /** The tip category its "I know this pack" switches off; empty for a tip without one. */
    private final String known;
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
        this(icon, text, notice, "");
    }

    public TipToast(ItemStack icon, Component text, String known) {
        this(icon, text, false, known);
    }

    private TipToast(ItemStack icon, Component text, boolean notice, String known) {
        this.icon = icon;
        this.notice = notice;
        this.text = text;
        this.known = known;
        LIVE.add(this);
    }

    /** A tip the game cleared, as when the player leaves the world, is no longer drawn and never says so. */
    private boolean isOnScreen() {
        return screenX >= 0 && Util.getMillis() - lastFrameMs < DRAWN_MS;
    }

    private static Optional<TipToast> basicsTip() {
        return LIVE.stream().filter(toast -> toast.isOnScreen() && !toast.known.isEmpty()).findFirst();
    }

    /** Whether the hint key now answers a tip on the basics, and not the lesson card. */
    static boolean takesHintKey() {
        return basicsTip().isPresent();
    }

    /** Switches off the category of the basics tip on screen; false when there is none. */
    static boolean dismissKnown() {
        Optional<TipToast> tip = basicsTip();
        tip.ifPresent(TipToast::dismissCategory);
        return tip.isPresent();
    }

    private void dismissCategory() {
        List.copyOf(LIVE).stream().filter(toast -> toast.known.equals(known)).forEach(toast -> {
            toast.closed = true;
            LIVE.remove(toast);
        });
        TutorialClient.request(Request.TIPS_KNOWN, known);
    }

    /** Whether the player can read {@code message} on a toast now. */
    public static boolean shows(String message) {
        return LIVE.stream().anyMatch(toast -> toast.screenX >= 0 && !toast.expired && toast.text.getString().equals(message));
    }

    /** Closes the tip under the mouse, if any. */
    static boolean click(double mouseX, double mouseY) {
        for (TipToast toast : java.util.List.copyOf(LIVE)) {
            if (toast.contains(mouseX, mouseY)) {
                if (toast.isOnKnown(mouseX, mouseY)) {
                    toast.dismissCategory();
                    return true;
                }
                toast.closed = true;
                LIVE.remove(toast);
                return true;
            }
        }
        return false;
    }

    @Override
    public int width() {
        // Beside the lesson card there is room to be wide, and a narrow tip would be too tall to clear the crosshair.
        ToastClearance.Area tracker = TutorialHud.trackerArea();
        int narrow = Math.max(TutorialHud.stackWidth(Minecraft.getInstance().getWindow().getGuiScaledWidth()), knownWidth());
        return tracker != null && tracker.x() > MAX_WIDTH * 1.5f ? MAX_WIDTH : Math.min(MAX_WIDTH, narrow);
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
        return height(lines().size()) + (known.isEmpty() ? 0 : KEY_H + 2);
    }

    static int height(int lines) {
        return Math.max(TILE, lines * LINE) + 2 * PAD + 1;
    }

    private boolean isOnKnown(double mouseX, double mouseY) {
        return !known.isEmpty() && mouseX >= screenX + TEXT_X && mouseY >= screenY + knownY();
    }

    private int knownWidth() {
        if (known.isEmpty()) {
            return 0;
        }
        float label = ArfKit.width(Component.translatable("gui.arffornia.tutorial.tip_known"), ArfKit.Font.BODY, SIZE);
        return (int) Math.ceil(TEXT_X + BrandPaint.kbdWidth(TutorialKeys.HINT.getTranslatedKeyMessage()) + 5 + label + PAD);
    }

    private int knownY() {
        return height() - 1 - PAD - KEY_H;
    }

    /** In the world a key does it; over a screen that key types or does nothing, so the words are the button. */
    private void drawKnown(GuiGraphics g) {
        Component label = Component.translatable("gui.arffornia.tutorial.tip_known");
        if (Minecraft.getInstance().screen != null) {
            BrandPaint.kbd(g, label, TEXT_X, knownY(), BrandPaint.TEXT);
            return;
        }
        int cap = BrandPaint.kbd(g, TutorialKeys.HINT.getTranslatedKeyMessage(), TEXT_X, knownY(), BrandPaint.TEXT);
        ArfKit.centredText(g, label, ArfKit.Font.BODY, SIZE, TEXT_X + cap + 5, knownY(), KEY_H, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
    }

    boolean contains(double mouseX, double mouseY) {
        return screenX >= 0 && mouseX >= screenX && mouseX < screenX + width() && mouseY >= screenY && mouseY < screenY + height();
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        int w = width();
        int h = height();
        long now = Util.getMillis();
        // Over the menu, the film or the death screen the tip waits, its time stopped, until they close.
        Screen screen = Minecraft.getInstance().screen;
        boolean placed = screen instanceof TutorialMenuScreen || screen instanceof DeathScreen || TutorialCamera.active() ? ToastClearance.held(g)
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
        TutorialPaint.lines(g, lines, SIZE, LINE, TEXT_X, (height(lines.size()) - 1 - lines.size() * LINE) / 2f, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        if (!known.isEmpty()) {
            drawKnown(g);
        }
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
