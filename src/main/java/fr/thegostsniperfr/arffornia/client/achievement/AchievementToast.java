package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/**
 * The achievement toast (spec 024 "The toast"): top right like vanilla advancements, the badge icon in its tier frame,
 * "Achievement unlocked" or "Secret found!", the name, 6 s, a short sound (a longer chime for gold and diamond).
 */
public final class AchievementToast implements Toast {
    public static final long DISPLAY_MS = 6000;
    private static final int MIN_WIDTH = 176;
    private static final int MAX_WIDTH = 250;
    private static final int TEXT_X = 36;

    private final ClientboundAchievementToastPacket packet;
    private final Tier tier;
    private final int width;
    private final List<FormattedText> lines;
    private boolean playedSound;
    /** Time actually on screen: a toast waiting for a screen to close (no room beside its controls) is not shown. */
    private long shownMs;
    private long lastFrameMs = -1;
    private boolean expired;

    public AchievementToast(ClientboundAchievementToastPacket packet) {
        this.packet = packet;
        this.tier = Tier.of(packet.tier());
        float headerW = ArfKit.width(header(), ArfKit.Font.LABEL, ArfKit.CAPTION)
                + (hasDetail() ? ArfKit.width(packet.detail(), ArfKit.Font.BODY, ArfKit.CAPTION) + 8 : 0);
        int wanted = TEXT_X + (int) Math.ceil(Math.max(headerW, ArfKit.width(second(), ArfKit.Font.UI, ArfKit.BODY))) + 8;
        this.width = Math.clamp(wanted, MIN_WIDTH, MAX_WIDTH);
        this.lines = ArfKit.wrap(second(), ArfKit.Font.UI, ArfKit.BODY, width - TEXT_X - 6, 2);
    }

    /** Shorter and quieter than something won. */
    private boolean isProgress() {
        return packet.kind() == ClientboundAchievementToastPacket.Kind.PROGRESS || packet.kind() == ClientboundAchievementToastPacket.Kind.CONTRACT;
    }

    /** A second figure on the header's line. */
    private boolean hasDetail() {
        return isProgress() || packet.kind() == ClientboundAchievementToastPacket.Kind.QUEST;
    }

    private boolean isPath() {
        return packet.kind() == ClientboundAchievementToastPacket.Kind.QUEST || packet.kind() == ClientboundAchievementToastPacket.Kind.LEVEL;
    }

    private Component second() {
        return packet.kind() == ClientboundAchievementToastPacket.Kind.BACKFILL ? packet.detail() : packet.title();
    }

    public long displayMs() {
        return isProgress() ? 4000 : DISPLAY_MS;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return lines.size() > 1 ? 43 : 34;
    }

    private Component header() {
        return switch (packet.kind()) {
            case UNLOCKED -> Component.translatable("toast.arffornia.achievement.unlocked");
            case SECRET -> Component.translatable("toast.arffornia.achievement.secret");
            case PROGRESS -> Component.translatable("toast.arffornia.achievement.progress_header");
            case BACKFILL -> packet.title();
            case QUEST -> Component.translatable("toast.arffornia.quest.done");
            case CONTRACT -> Component.translatable("toast.arffornia.contract");
            case LEVEL -> Component.translatable("toast.arffornia.quest.level");
        };
    }

    @Override
    public Visibility render(GuiGraphics graphics, ToastComponent toasts, long timeSinceLastVisible) {
        int rim = 0xFF000000 | tier.colour();
        int w = width();
        int h = height();
        long now = Util.getMillis();
        boolean placed = ToastClearance.place(graphics, w, h);
        if (placed && !expired && lastFrameMs >= 0) {
            shownMs += now - lastFrameMs;
        }
        lastFrameMs = now;
        if (!placed) {
            return expired ? Visibility.HIDE : Visibility.SHOW;
        }
        ArfKit.framed(graphics, 0, 0, w, h, ArfKit.CUT, 0, ArfKit.CUT, 0, rim, ArfTokens.SURFACE);
        AchievementBadge.draw(graphics, packet.icon(), tier, 6, (h - 24) / 2, 24, false);

        int top = isPath() && lines.size() == 1 ? 7 : 5;
        ArfKit.text(graphics, header(), ArfKit.Font.LABEL, ArfKit.CAPTION, TEXT_X, top,
                packet.kind() == ClientboundAchievementToastPacket.Kind.SECRET ? ArfTokens.TIER_8 : ArfKit.GOLD, TutorialPaint.Align.LEFT);
        ArfKit.lines(graphics, lines, ArfKit.BODY, 11, TEXT_X, top + 10, ArfTokens.TEXT);
        if (hasDetail()) {
            ArfKit.text(graphics, packet.detail(), ArfKit.Font.BODY, ArfKit.CAPTION, w - 6, top, ArfTokens.TEXT_MUTED, TutorialPaint.Align.RIGHT);
        }

        if (!playedSound && !expired && shownMs > 0) {
            playedSound = true;
            var sound = isProgress() ? SoundEvents.EXPERIENCE_ORB_PICKUP
                    : tier.isHigh() ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP;
            toasts.getMinecraft().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, 0.6F));
        }
        if (expired || shownMs >= displayMs() * toasts.getNotificationDisplayTimeMultiplier()) {
            expired = true;
            return Visibility.HIDE;
        }
        return Visibility.SHOW;
    }
}
