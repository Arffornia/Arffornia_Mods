package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.Keybindings;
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

/**
 * The title of a stage that opened and one sentence under it: what is new and what to do. On the left, the one side no
 * other notice uses, so the middle stays free for the rocket. Toasts wait until it is gone, and it waits for an open screen to close.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StageTitle {
    private static final long SHOWN_MS = 12_000, SLIDE_MS = 500;
    private static final float TITLE = 34, SMALL = 9;
    private static final int LINE = 12, WIDTH = 156, PAD = 9;
    /** From the card's top: the title leaves room for the accent of a capital, the sentence for the title. */
    private static final int TITLE_TOP = 24, TEXT_TOP = 66;
    /** Of the window: how far from its edge, and how high. */
    private static final float LEFT = 0.03F, TOP = 0.2F;

    @Nullable
    private static ClientboundStageOpenedPacket shown;
    private static long shownMs;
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
        return news.goals() > 0 ? text("goals." + how, news.goals(), key) : text("next." + how, key);
    }

    private static void render(GuiGraphics g) {
        long now = Util.getMillis(), elapsed = Math.min(100, now - lastFrame);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        if (shown == null || !hasRoom(mc)) {
            return;
        }
        if (shownMs == 0 && !shown.isLiftingOff()) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 0.7F));
        }
        shownMs += Math.max(1, elapsed);
        if (shownMs >= SHOWN_MS) {
            shown = null;
            return;
        }
        card(g, shown, TutorialPaint.easeOut(TutorialPaint.clamp01(Math.min(shownMs, SHOWN_MS - shownMs) / (float) SLIDE_MS)));
    }

    /** {@code in} is 0 beyond the edge of the window, 1 in place. */
    private static void card(GuiGraphics g, ClientboundStageOpenedPacket news, float in) {
        List<FormattedText> lines = ArfKit.wrap(sentence(news), ArfKit.Font.STRONG, SMALL, WIDTH - 2 * PAD, 6);
        int h = TEXT_TOP + lines.size() * LINE + PAD - 2;
        int x = Math.round(g.guiWidth() * LEFT - (1 - in) * (WIDTH + g.guiWidth() * LEFT)), y = Math.round(g.guiHeight() * TOP);
        BrandPaint.panel(g, x, y, WIDTH, h, BrandPaint.HUD_GLASS);
        BrandPaint.eyebrow(g, text(news.isLiftingOff() ? "liftoff" : "eyebrow"), x + PAD, y + PAD - 1, BrandPaint.ACCENT, true);
        BrandPaint.wordmark(g, text("title", news.stage()), x + PAD, y + TITLE_TOP, TITLE);
        TutorialPaint.lines(g, lines, SMALL, LINE, x + PAD, y + TEXT_TOP, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
    }
}
