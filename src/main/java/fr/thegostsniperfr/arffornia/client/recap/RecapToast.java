package fr.thegostsniperfr.arffornia.client.recap;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.client.achievement.AchievementToasts;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.StageTitle;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.network.ClientboundRecapPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The card of what happened while the player was away. It steps aside for a menu, a tutorial, a launch or a stage title,
 * and comes back with the time it had left. It leaves the toast column meanwhile, so that other cards are not kept waiting.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class RecapToast implements Toast {
    private static final long DISPLAY_MS = 20_000, MS_PER_LONG_LINE = 1500;
    /** Lines read within {@link #DISPLAY_MS}. */
    private static final int SHORT_LINES = 6;
    /** The recap is news of the return: after this long it is no longer worth an interruption, and its next step may be done. */
    private static final long PATIENCE_MS = 10 * 60_000;
    /** What greets a player on arrival opens first. */
    private static final int ARRIVAL_TICKS = 100;
    /** The game slides a closed card out for 600 ms, during which it must not be added again. */
    private static final long SLIDE_OUT_MS = 1000;
    private static final long LONGEST_FRAME_MS = 100;
    /** All the slots of the game's toast column: a card that asks for more would never be shown. */
    private static final int MOST_SLOTS = 5;
    /** Of the window's height: the card ends above the hotbar. */
    private static final float TALLEST = 0.7F;
    private static final int PAD = 7, TILE = 14, LINE = 11, MOST_LINES = 12, GAP = 4, KEY_H = 13;
    private static final int TOP = PAD + TILE + 5;

    private enum State { WAITING, UP, CLOSED }

    @Nullable
    private static RecapToast current;

    private final ClientboundRecapPacket recap;
    private final BooleanSupplier hasGraph;
    private final long arrivedAt = Util.getMillis();
    private State state = State.WAITING;
    private long notBefore;
    private long shownMs;
    private long lastFrameMs;
    @Nullable
    private ToastClearance.Area area;

    private RecapToast(ClientboundRecapPacket recap, BooleanSupplier hasGraph) {
        this.recap = recap;
        this.hasGraph = hasGraph;
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        private Setup() {
        }

        @SubscribeEvent
        static void onSetup(FMLClientSetupEvent event) {
            ClientboundRecapPacket.showWith(recap -> current = new RecapToast(recap, WebProgression::isAvailable));
        }
    }

    /** Puts the card up at once, for screenshots. */
    public static void showForTests(ClientboundRecapPacket recap, boolean hasGraph) {
        RecapToast toast = new RecapToast(recap, () -> hasGraph);
        toast.state = State.UP;
        current = toast;
        Minecraft.getInstance().getToasts().addToast(toast);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        RecapToast toast = current;
        if (toast == null || toast.state != State.WAITING) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        if (now - toast.arrivedAt > PATIENCE_MS) {
            current = null;
        } else if (now >= toast.notBefore && mc.player != null && mc.player.tickCount > ARRIVAL_TICKS && hasRoom(mc) && !AchievementToasts.isBusy()) {
            toast.state = State.UP;
            mc.getToasts().addToast(toast);
        }
    }

    private static boolean hasRoom(Minecraft mc) {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        return (mc.screen == null || mc.screen instanceof ChatScreen) && (step == null || !step.visible()) && !TutorialCamera.active()
                && !StageTitle.isUp() && !RocketClient.isLaunching() && !RocketClient.followsLaunch();
    }

    @SubscribeEvent
    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        current = null;
    }

    /** Closes the card on screen; false when there is none, or when it still queues behind other toasts. */
    public static boolean dismiss() {
        if (current == null || current.state != State.UP || current.area == null) {
            return false;
        }
        current.close();
        return true;
    }

    /** The chat is the one screen the card stays beside, and it frees the mouse. */
    @SubscribeEvent
    static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
        ToastClearance.Area card = current == null || current.state != State.UP ? null : current.area;
        if (event.getButton() == 0 && card != null && event.getScreen() instanceof ChatScreen
                && card.overlaps(new ToastClearance.Area((float) event.getMouseX(), (float) event.getMouseY(), 0, 0))) {
            dismiss();
            event.setCanceled(true);
        }
    }

    private void close() {
        state = State.CLOSED;
        if (current == this) {
            current = null;
        }
    }

    /** The card at the scale it is drawn at, {@code fit} times the window's. */
    private record Page(float fit, int width, int height, List<List<FormattedText>> paragraphs) {
        boolean hasIcon() {
            return width == TutorialHud.WIDE;
        }
    }

    /** At most 30 % of the window wide, like the rest of the HUD: one scale smaller rather than narrow, where long facts would be left out. */
    private Page page() {
        var window = Minecraft.getInstance().getWindow();
        int current = Math.max(1, (int) window.getGuiScale()), room = (int) (window.getWidth() * 0.3F);
        int wide = Math.min(current, room / TutorialHud.WIDE);
        boolean isWide = wide >= Math.min(2, current) && wide >= current - 1;
        int width = isWide ? TutorialHud.WIDE : TutorialHud.NARROW;
        float fit = (isWide ? wide : Math.clamp(room / TutorialHud.NARROW, 1, current)) / (float) current;
        FitScale.enter(fit);
        try {
            List<List<FormattedText>> paragraphs = paragraphs(width - 2 * PAD, tallest(window.getGuiScaledWidth(), window.getGuiScaledHeight(), TutorialHud.targetLineArea()) / fit);
            return new Page(fit, width, heightOf(paragraphs), paragraphs);
        } finally {
            FitScale.exit();
        }
    }

    /** In GUI px. The goal line hides under a card, so the card gives way when the line stands below it. */
    static float tallest(int windowWidth, int windowHeight, @Nullable ToastClearance.Area goal) {
        float highest = windowHeight * TALLEST;
        boolean isBelow = goal != null && goal.y() + goal.h() / 2 > windowHeight / 2F && goal.x() + goal.w() > windowWidth * 0.7F;
        return isBelow ? Math.min(highest, goal.y() - GAP) : highest;
    }

    @Override
    public int width() {
        return Mth.ceil(page().width() * page().fit());
    }

    @Override
    public int height() {
        return Mth.ceil(page().height() * page().fit());
    }

    @Override
    public int slotCount() {
        return Math.min(MOST_SLOTS, Mth.positiveCeilDiv(height(), SLOT_HEIGHT));
    }

    /** Without the graph's page, words say where the next goal is instead of its key. */
    private boolean hasGraphKey() {
        return !recap.next().isEmpty() && hasGraph.getAsBoolean();
    }

    private int heightOf(List<List<FormattedText>> paragraphs) {
        return TOP + paragraphs.stream().mapToInt(lines -> lines.size() * LINE + GAP).sum() + (hasGraphKey() ? KEY_H + GAP : 0) + KEY_H + PAD;
    }

    /** The facts then the next step, wrapped. Without room the least useful facts give way, never the next step. */
    private List<List<FormattedText>> paragraphs(int width, float highest) {
        List<List<FormattedText>> paragraphs = new ArrayList<>(recap.facts().stream().map(fact -> wrap(fact, ArfKit.Font.BODY, width)).toList());
        boolean hasNext = !recap.next().isEmpty();
        if (hasNext) {
            paragraphs.add(wrap(hasGraphKey() ? recap.next() : recap.next() + " " + Component.translatable("toast.arffornia.recap.post").getString(), ArfKit.Font.STRONG, width));
        }
        while (paragraphs.size() > 1 && heightOf(paragraphs) > highest) {
            paragraphs.remove(paragraphs.size() - (hasNext ? 2 : 1));
        }
        return paragraphs;
    }

    /** Team names are written by players: no formatting codes. A French quote or colon never starts or ends a line alone. */
    static String readable(String text) {
        return StringUtil.filterText(text).replace("« ", "«\u00A0").replace(" »", "\u00A0»").replace(" :", "\u00A0:");
    }

    private static List<FormattedText> wrap(String text, ArfKit.Font font, int width) {
        return ArfKit.wrap(WebsiteText.of(readable(text)), font, BrandPaint.SIZE, width, MOST_LINES);
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        long now = Util.getMillis();
        // The game keeps the toasts it queued when the player leaves the world.
        boolean isForgotten = state != State.CLOSED && current != this;
        if (state == State.UP && !hasRoom(toasts.getMinecraft())) {
            state = State.WAITING;
            notBefore = now + SLIDE_OUT_MS;
        }
        if (state == State.WAITING || isForgotten) {
            area = null;
            return Visibility.HIDE;
        }
        Page page = page();
        int w = Mth.ceil(page.width() * page.fit()), h = Mth.ceil(page.height() * page.fit());
        int lines = page.paragraphs().stream().mapToInt(List::size).sum();
        boolean isPlaced = ToastClearance.place(g, w, h);
        if (isPlaced) {
            shownMs += Math.min(LONGEST_FRAME_MS, now - lastFrameMs);
            Vector3f corner = g.pose().last().pose().transformPosition(new Vector3f());
            area = new ToastClearance.Area(corner.x(), corner.y(), w, h);
            g.pose().pushPose();
            g.pose().scale(page.fit(), page.fit(), 1);
            FitScale.enter(page.fit());
            try {
                draw(g, page);
            } finally {
                FitScale.exit();
                g.pose().popPose();
            }
        } else {
            area = null;
        }
        lastFrameMs = now;
        if (state == State.UP && shownMs >= (DISPLAY_MS + MS_PER_LONG_LINE * Math.max(0, lines - SHORT_LINES)) * toasts.getNotificationDisplayTimeMultiplier()) {
            close();
        }
        return state == State.UP ? Visibility.SHOW : Visibility.HIDE;
    }

    private void draw(GuiGraphics g, Page page) {
        int w = page.width(), h = page.height();
        List<List<FormattedText>> paragraphs = page.paragraphs();
        BrandPaint.cutBox(g, 0, 0, w, h, 5, BrandPaint.HUD_GLASS);
        BrandPaint.cutEdge(g, 0, 0, w, h, 5, BrandPaint.EDGE);
        GuiLint.box(g, "panel", 0, 0, w, h, BrandPaint.EDGE, 0, "", false);
        if (page.hasIcon()) {
            BrandPaint.tile(g, PAD, PAD, TILE, true, new ItemStack(Items.CLOCK));
        }
        ArfKit.centredText(g, Component.translatable("toast.arffornia.recap.title"), ArfKit.Font.DISPLAY, ArfKit.BODY, page.hasIcon() ? PAD + TILE + 6 : PAD, PAD, TILE, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        int y = TOP;
        for (int i = 0; i < paragraphs.size(); i++) {
            boolean isNext = i == paragraphs.size() - 1 && !recap.next().isEmpty();
            ArfKit.lines(g, paragraphs.get(i), BrandPaint.SIZE, LINE, PAD, y, isNext ? BrandPaint.GOLD : BrandPaint.TEXT);
            y += paragraphs.get(i).size() * LINE + GAP;
        }
        if (hasGraphKey()) {
            keyRow(g, Keybindings.OPEN_GRAPH_KEY.getTranslatedKeyMessage(), Component.translatable("toast.arffornia.recap.graph"), y);
            y += KEY_H + GAP;
        }
        Component close = Component.translatable("gui.arffornia.guide.close");
        if (Minecraft.getInstance().screen != null) {
            BrandPaint.kbd(g, close, PAD, y, BrandPaint.TEXT);
            return;
        }
        keyRow(g, TutorialKeys.HINT.getTranslatedKeyMessage(), close, y);
    }

    private static void keyRow(GuiGraphics g, Component key, Component does, int y) {
        int cap = BrandPaint.kbd(g, key, PAD, y, BrandPaint.TEXT);
        ArfKit.centredText(g, does, ArfKit.Font.BODY, BrandPaint.SIZE, PAD + cap + 5, y, KEY_H, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
    }
}
