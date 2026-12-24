package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.client.rocket.StageCountdown;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.network.ClientboundStageOpenedPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.OptionalInt;

/**
 * The countdown of the biggest flight, then the title of the stage that opened and one sentence under it: what is new and what to do. On the left, the one side no
 * other notice uses, so the middle stays free for the rocket. Toasts wait until it is gone, and it waits for an open screen to close.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StageTitle {
    /** A screen kept the title waiting longer than this: the lift-off is over. */
    private static final long STILL_LIFTING_MS = 4000;
    private static final long SHOWN_MS = 12_000, SLIDE_MS = 500;
    private static final float TITLE = 34, SMALL = 9;
    private static final int LINE = 12, WIDTH = 156, PAD = 9;
    /** From the card's top: the title leaves room for the accent of a capital, the sentence for the title. */
    private static final int TITLE_TOP = 24, TEXT_TOP = 66;
    /** Of the window: how far from its edge, and how high. */
    private static final float LEFT = 0.03F, TOP = 0.2F;
    /** Clear of the flight banner, whose height is fixed. */
    private static final int UNDER_BANNER = 58;

    @Nullable
    private static ClientboundStageOpenedPacket shown;
    private static long shownMs;
    private static long toldAt;
    private static long lastFrame;

    private StageTitle() {
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        private Setup() {
        }

        @SubscribeEvent
        static void onSetup(FMLClientSetupEvent event) {
            ClientboundStageOpenedPacket.showWith(StageTitle::show);
        }

        @SubscribeEvent
        static void onLayers(RegisterGuiLayersEvent event) {
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "stage_title"), (graphics, delta) -> render(graphics));
        }
    }

    public static void show(ClientboundStageOpenedPacket news) {
        shown = news;
        shownMs = 0;
        toldAt = Util.getMillis();
    }

    @SubscribeEvent
    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        shown = null;
    }

    private static boolean hasRoom(Minecraft mc) {
        return !mc.options.hideGui && (mc.screen == null || mc.screen instanceof ChatScreen) && !TutorialCamera.active();
    }

    /** On screen now: whatever else has something to say waits. */
    public static boolean isUp() {
        return shown != null && hasRoom(Minecraft.getInstance());
    }

    private static Component text(String key, Object... with) {
        return Component.translatable("gui.arffornia.stage_opened." + key, with);
    }

    private static Component sentence(ClientboundStageOpenedPacket news) {
        String how = WebProgression.isAvailable() ? "graph" : "post";
        Component key = Keybindings.OPEN_GRAPH_KEY.getTranslatedKeyMessage();
        String count = news.goals() == 1 ? "goals_one." : "goals.";
        if (news.hasGoal() && news.goals() > 0) {
            return text(count + "busy", news.goals());
        }
        return news.goals() > 0 ? text(count + how, news.goals(), key) : text("next." + how, key);
    }

    private static void render(GuiGraphics g) {
        long now = Util.getMillis(), elapsed = Math.min(100, now - lastFrame);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        if (!hasRoom(mc)) {
            return;
        }
        if (shown == null) {
            OptionalInt left = StageCountdown.secondsLeft();
            if (left.isPresent()) {
                card(g, text("countdown"), text("countdown.seconds", left.getAsInt()), List.of(), 1);
            }
            return;
        }
        if (shownMs == 0 && shown.isLiftingOff() && now - toldAt > STILL_LIFTING_MS) {
            shown = new ClientboundStageOpenedPacket(shown.stage(), shown.goals(), shown.hasGoal(), false);
        }
        if (shownMs == 0 && !shown.isLiftingOff()) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 0.7F));
        }
        shownMs += Math.max(1, elapsed);
        if (shownMs >= SHOWN_MS) {
            shown = null;
            return;
        }
        card(g, text(shown.isLiftingOff() ? "liftoff" : "eyebrow"), text("title", shown.stage()), ArfKit.wrap(sentence(shown), ArfKit.Font.STRONG, SMALL, WIDTH - 2 * PAD, 6),
                TutorialPaint.easeOut(TutorialPaint.clamp01(Math.min(shownMs, SHOWN_MS - shownMs) / (float) SLIDE_MS)));
    }

    /** {@code in} is 0 beyond the edge of the window, 1 in place. */
    private static void card(GuiGraphics g, Component over, Component title, List<FormattedText> lines, float in) {
        int h = TEXT_TOP + lines.size() * LINE + (lines.isEmpty() ? 0 : PAD - 2);
        float left = g.guiWidth() * LEFT;
        int x = Math.round(left - (1 - in) * (WIDTH + left)), y = Math.max(UNDER_BANNER, Math.round(g.guiHeight() * TOP));
        BrandPaint.panel(g, x, y, WIDTH, h, BrandPaint.HUD_GLASS);
        BrandPaint.eyebrow(g, over, x + PAD, y + PAD - 1, BrandPaint.ACCENT, true);
        // Flat: the wordmark's shading does not reach the accent of a capital nor the tail of a letter.
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, TITLE, x + PAD, y + TITLE_TOP, BrandPaint.GOLD, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, lines, SMALL, LINE, x + PAD, y + TEXT_TOP, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
    }
}
