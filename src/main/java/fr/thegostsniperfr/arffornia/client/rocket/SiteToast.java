package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundSiteNoticePacket;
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

import java.util.List;

/** The launch site was built further or grew: one card, taken over by the next news while it is still up. */
public final class SiteToast implements Toast {
    private static final long DISPLAY_MS = 7000;
    private static final int WIDEST = 188, PAD = 7, TILE = 18, TEXT_X = PAD + TILE + 6, LINE = 11;

    private Component title;
    private List<Component> body;
    private long shownMs;
    private long lastFrameMs = -1;
    private boolean isExpired;

    private SiteToast(ClientboundSiteNoticePacket news) {
        tell(news);
    }

    public static void show(ClientboundSiteNoticePacket news) {
        SiteToast up = Minecraft.getInstance().getToasts().getToast(SiteToast.class, NO_TOKEN);
        if (up != null && !up.isExpired) {
            up.tell(news);
        } else {
            Minecraft.getInstance().getToasts().addToast(new SiteToast(news));
        }
        if (news.phase() == 0) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_POWER_SELECT, 1, 0.6F));
        }
    }

    private void tell(ClientboundSiteNoticePacket news) {
        shownMs = 0;
        boolean isBuilt = news.phase() > 0, isFinished = news.phase() >= ElevatorPhases.LAST;
        title = isFinished ? Component.translatable("toast.arffornia.site.finished")
                : isBuilt ? Component.translatable("toast.arffornia.site.built", ElevatorPhases.name(news.phase()), news.phase(), ElevatorPhases.LAST)
                : Component.translatable("toast.arffornia.site.grown");
        Component what = Component.translatable(news.level() > 0 ? "toast.arffornia.site.level." + news.level() : "toast.arffornia.site.phase." + news.phase());
        body = news.isMoved() ? List.of(what, Component.translatable("toast.arffornia.site.moved")) : List.of(what);
    }

    @Override
    public int width() {
        return Math.min(WIDEST, TutorialHud.stackWidth(Minecraft.getInstance().getWindow().getGuiScaledWidth()));
    }

    private float textWidth() {
        return width() - TEXT_X - PAD;
    }

    private List<FormattedText> titleLines() {
        return ArfKit.wrap(title, ArfKit.Font.DISPLAY, ArfKit.BODY, textWidth(), 2);
    }

    private List<FormattedText> bodyLines() {
        return body.stream().flatMap(line -> ArfKit.wrap(line, ArfKit.Font.BODY, BrandPaint.SIZE, textWidth(), 4).stream()).toList();
    }

    @Override
    public int height() {
        return Math.max(TILE, titleLines().size() * 12 + 1 + bodyLines().size() * LINE) + 2 * PAD;
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        int w = width(), h = height();
        long now = Util.getMillis();
        boolean isPlaced = ToastClearance.place(g, w, h);
        if (isPlaced && lastFrameMs >= 0) {
            shownMs += now - lastFrameMs;
        }
        lastFrameMs = now;
        if (isPlaced) {
            BrandPaint.cutBox(g, 0, 0, w, h, 5, BrandPaint.HUD_GLASS);
            BrandPaint.cutEdge(g, 0, 0, w, h, 5, BrandPaint.EDGE);
            GuiLint.box(g, "panel", 0, 0, w, h, BrandPaint.EDGE, 0, "", false);
            BrandPaint.tile(g, PAD, PAD, TILE, true, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
            List<FormattedText> head = titleLines();
            ArfKit.lines(g, head, ArfKit.BODY, 12, TEXT_X, PAD - 1, BrandPaint.TEXT);
            ArfKit.lines(g, bodyLines(), BrandPaint.SIZE, LINE, TEXT_X, PAD + head.size() * 12, BrandPaint.MUTED);
        }
        isExpired |= shownMs >= DISPLAY_MS * toasts.getNotificationDisplayTimeMultiplier();
        return isExpired ? Visibility.HIDE : Visibility.SHOW;
    }
}
