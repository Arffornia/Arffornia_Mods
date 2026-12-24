package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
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
 * The title of a stage that opened, above the middle of the view, and under it one sentence: what is new and what to do.
 * The middle stays free for the rocket. Toasts wait until it is gone, and it waits for an open screen to close.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StageTitle {
    private static final long TITLE_MS = 6000, ALL_MS = 12_000, FADE_MS = 500;
    private static final float TITLE = 34, SMALL = 9;
    private static final int LINE = 12, WIDEST = 240, PAD = 8;
    /** Of the window's height: where the title starts and where the sentence does. */
    private static final float TITLE_AT = 0.19F, SENTENCE_AT = 0.6F;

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
        if (shownMs >= ALL_MS) {
            shown = null;
            return;
        }
        float middle = g.guiWidth() / 2F;
        if (shownMs < TITLE_MS) {
            title(g, text(shown.isLiftingOff() ? "liftoff" : "eyebrow"), text("title", shown.stage()), middle, slide(TITLE_MS));
        }
        sentence(g, sentence(shown), middle, slide(ALL_MS));
    }

    /** 0 off its place, 1 on it. */
    private static float slide(long until) {
        return TutorialPaint.easeOut(TutorialPaint.clamp01(Math.min(shownMs, until - shownMs) / (float) FADE_MS));
    }

    private static void title(GuiGraphics g, Component over, Component title, float middle, float in) {
        float w = Math.max(ArfKit.width(title, ArfKit.Font.DISPLAY, TITLE), BrandPaint.eyebrowWidth(over, true)) + 4 * PAD, h = TITLE + 22;
        int x = Math.round(middle - w / 2), y = Math.round(g.guiHeight() * TITLE_AT * in - (1 - in) * h), boxW = Math.round(w), boxH = Math.round(h);
        BrandPaint.panel(g, x, y, boxW, boxH, BrandPaint.HUD_GLASS);
        BrandPaint.eyebrow(g, over, middle - BrandPaint.eyebrowWidth(over, true) / 2, y + 7, BrandPaint.ACCENT, true);
        BrandPaint.wordmark(g, title, middle - ArfKit.width(title, ArfKit.Font.DISPLAY, TITLE) / 2, y + 17, TITLE);
        GuiLint.box(g, "stage_title", x, y, boxW, boxH, BrandPaint.EDGE, 0, "", false);
    }

    private static void sentence(GuiGraphics g, Component text, float middle, float in) {
        float room = Math.min(WIDEST, g.guiWidth() - 4 * PAD);
        List<FormattedText> lines = ArfKit.wrap(text, ArfKit.Font.STRONG, SMALL, room, 4);
        float widest = (float) lines.stream().mapToDouble(line -> ArfKit.width(Component.literal(line.getString()), ArfKit.Font.STRONG, SMALL)).max().orElse(0);
        int w = Math.round(widest) + 2 * PAD, h = lines.size() * LINE + 2 * PAD - 3;
        int x = Math.round(middle - w / 2F), y = Math.round(g.guiHeight() * SENTENCE_AT + (1 - in) * (g.guiHeight() * (1 - SENTENCE_AT) + 1));
        BrandPaint.panel(g, x, y, w, h, BrandPaint.HUD_GLASS);
        TutorialPaint.lines(g, lines, SMALL, LINE, middle, y + PAD - 1, BrandPaint.TEXT, TutorialPaint.Align.CENTER);
    }
}
