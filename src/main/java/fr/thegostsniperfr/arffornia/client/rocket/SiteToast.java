package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundSiteNoticePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A card of the team's launch site. That it was built further or grew is one card, taken over by the next step while it
 * is still up; what a launch brings (a key, a gift, a teammate's achievement) has a card each.
 */
public final class SiteToast implements Toast {
    private static final long DISPLAY_MS = 7000, MS_PER_LONG_LINE = 1500;
    /** Lines read within {@link #DISPLAY_MS}. */
    private static final int SHORT_LINES = 3, WRAPPED_LINES = 7;
    /** All the slots of the game's toast column: a taller card would never be shown. */
    private static final int MOST_SLOTS = 5;
    /** What finds the card of the site's own steps again; the other cards are each their own. */
    private static final Object SITE = new Object();
    private static final int WIDEST = 188, PAD = 7, TILE = 18, TEXT_X = PAD + TILE + 6, LINE = 11;

    private record News(ItemStack icon, Component title, List<Component> body) {
        static News of(ClientboundSiteNoticePacket step) {
            boolean isBuilt = step.phase() > 0, isFinished = step.phase() >= ElevatorPhases.LAST;
            Component title = isFinished ? Component.translatable("toast.arffornia.site.finished")
                    : isBuilt ? Component.translatable("toast.arffornia.site.built", ElevatorPhases.name(step.phase()), step.phase(), ElevatorPhases.LAST)
                    : Component.translatable("toast.arffornia.site.grown");
            Component what = Component.translatable(step.level() > 0 ? "toast.arffornia.site.level." + step.level() : "toast.arffornia.site.phase." + step.phase());
            return new News(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), title, step.isMoved() ? List.of(what, Component.translatable("toast.arffornia.site.moved")) : List.of(what));
        }
    }

    private final Object token;
    private News news;
    private int slots;
    private long shownMs;
    private long lastFrameMs = -1;
    private boolean isExpired;
    /** What lay on the quay when a card that says one can deliver came up, or -1 for the other cards. */
    private int quayBefore = -1;

    private SiteToast(Object token, News news) {
        this.token = token;
        this.news = news;
        this.slots = slotsFor(height());
    }

    public static void show(ClientboundSiteNoticePacket step) {
        ToastComponent toasts = Minecraft.getInstance().getToasts();
        SiteToast up = toasts.getToast(SiteToast.class, SITE), next = new SiteToast(SITE, News.of(step));
        next.quayBefore = step.phase() == ElevatorPhases.DELIVERY_PHASE ? onTheQuay() : -1;
        if (up != null && !up.isExpired && next.slots <= up.slots) {
            up.news = next.news;
            up.quayBefore = next.quayBefore;
            up.shownMs = 0;
        } else {
            if (up != null) {
                up.isExpired = true;
            }
            toasts.addToast(next);
        }
        if (step.phase() == 0) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_POWER_SELECT, 1, 0.6F));
        }
    }

    public static void show(ClientboundTeamNewsPacket brought) {
        Minecraft.getInstance().getToasts().addToast(new SiteToast(new Object(), new News(brought.icon(), brought.title(), brought.lines())));
    }

    /** How much of its goal the player's team has on the quay, as far as this client sees. */
    private static int onTheQuay() {
        long team = SyncedProgressionState.get().id();
        return SpaceElevatorBlockEntity.clientElevators().stream().filter(elevator -> elevator.getLinkedProgressionId() == team)
                .flatMap(elevator -> elevator.wants().stream()).filter(Want::isGoal).mapToInt(Want::given).sum();
    }

    private static int slotsFor(int height) {
        return Math.min(MOST_SLOTS, Mth.positiveCeilDiv(height, SLOT_HEIGHT));
    }

    @Override
    public Object getToken() {
        return token;
    }

    /** What the card was given room for when it came up: a shorter one that takes it over leaves the rest empty. */
    @Override
    public int slotCount() {
        return slots;
    }

    @Override
    public int width() {
        return Math.min(WIDEST, TutorialHud.stackWidth(Minecraft.getInstance().getWindow().getGuiScaledWidth()));
    }

    private float textWidth() {
        return width() - TEXT_X - PAD;
    }

    private List<FormattedText> titleLines() {
        return ArfKit.wrap(news.title(), ArfKit.Font.DISPLAY, ArfKit.BODY, textWidth(), 2);
    }

    private List<FormattedText> bodyLines() {
        return news.body().stream().flatMap(line -> ArfKit.wrap(line, ArfKit.Font.BODY, BrandPaint.SIZE, textWidth(), WRAPPED_LINES).stream()).toList();
    }

    @Override
    public int height() {
        return Math.max(TILE, titleLines().size() * 12 + 1 + bodyLines().size() * LINE) + 2 * PAD;
    }

    private long displayMs() {
        return DISPLAY_MS + MS_PER_LONG_LINE * Math.max(0, bodyLines().size() - SHORT_LINES);
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        if (quayBefore >= 0 && onTheQuay() != quayBefore) {
            // Somebody delivers already: the card has nothing left to teach, even if it waited for its turn until now.
            isExpired = true;
            return Visibility.HIDE;
        }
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
            BrandPaint.tile(g, PAD, PAD, TILE, true, news.icon());
            List<FormattedText> head = titleLines();
            ArfKit.lines(g, head, ArfKit.BODY, 12, TEXT_X, PAD - 1, BrandPaint.TEXT);
            ArfKit.lines(g, bodyLines(), BrandPaint.SIZE, LINE, TEXT_X, PAD + head.size() * 12, BrandPaint.MUTED);
        }
        isExpired |= shownMs >= displayMs() * toasts.getNotificationDisplayTimeMultiplier();
        return isExpired ? Visibility.HIDE : Visibility.SHOW;
    }
}
