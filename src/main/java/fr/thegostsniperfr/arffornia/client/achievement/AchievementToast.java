package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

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
    private final List<FormattedCharSequence> lines;
    private boolean playedSound;
    /** Time spent waiting for a screen to close (no room beside its controls): it does not count as shown. */
    private long heldMs;
    private long lastFrameMs = -1;

    public AchievementToast(ClientboundAchievementToastPacket packet) {
        this.packet = packet;
        this.tier = Tier.of(packet.tier());
        Font font = Minecraft.getInstance().font;
        Component second = second();
        int wanted = TEXT_X + Math.max(font.width(header()) + (isProgress() ? font.width(packet.detail()) + 8 : 0), font.width(second)) + 8;
        this.width = Math.clamp(wanted, MIN_WIDTH, MAX_WIDTH);
        List<FormattedCharSequence> split = font.split(second, width - TEXT_X - 6);
        this.lines = split.subList(0, Math.min(2, split.size()));
    }

    private boolean isProgress() {
        return packet.kind() == ClientboundAchievementToastPacket.Kind.PROGRESS;
    }

    private Component second() {
        return packet.kind() == ClientboundAchievementToastPacket.Kind.BACKFILL ? packet.detail() : packet.title();
    }

    public long displayMs() {
        return packet.kind() == ClientboundAchievementToastPacket.Kind.PROGRESS ? 4000 : DISPLAY_MS;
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
        };
    }

    @Override
    public Visibility render(GuiGraphics graphics, ToastComponent toasts, long timeSinceLastVisible) {
        int rim = 0xFF000000 | tier.colour();
        int w = width();
        int h = height();
        long now = Util.getMillis();
        boolean placed = ToastClearance.place(graphics, w, h);
        if (!placed && lastFrameMs >= 0) {
            heldMs += now - lastFrameMs;
        }
        lastFrameMs = now;
        if (!placed) {
            return Visibility.SHOW;
        }
        long shownMs = timeSinceLastVisible - heldMs;
        GuiLint.box(graphics, "toast", 0, 0, w, h, 0, 0, "", false);
        graphics.fill(0, 0, w, h, rim);
        graphics.fillGradient(1, 1, w - 1, h - 1, 0xF2241A27, 0xF2140E16);
        graphics.fill(1, 1, 3, h - 1, rim);
        AchievementBadge.draw(graphics, packet.icon(), tier, 6, (h - 24) / 2, 24, false);

        Font font = toasts.getMinecraft().font;
        graphics.drawString(font, header().copy().withStyle(packet.kind() == ClientboundAchievementToastPacket.Kind.SECRET
                ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.YELLOW), TEXT_X, 6, 0xFFFFFF, false);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), TEXT_X, 18 + i * 10, 0xFFFFFF, false);
        }
        if (isProgress()) {
            graphics.drawString(font, packet.detail(), w - 6 - font.width(packet.detail()), 6, 0xFFB9ADB6, false);
        }

        if (!playedSound && shownMs > 0) {
            playedSound = true;
            var sound = packet.kind() == ClientboundAchievementToastPacket.Kind.PROGRESS ? SoundEvents.EXPERIENCE_ORB_PICKUP
                    : tier.isHigh() ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP;
            toasts.getMinecraft().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, 0.6F));
        }
        return shownMs >= displayMs() * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
