package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket.Row;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket.Tip;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import fr.thegostsniperfr.arffornia.client.ponder.ArfforniaPonder;
import fr.thegostsniperfr.arffornia.client.rules.RulePictures;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Locale;

/**
 * The tutorial menu of spec 023 ({@code /tutorial}, the menu key, the chip): the welcome card's four choices, so
 * closing the card loses nothing; the tutorials with their length and
 * status and Start, Resume, Replay or Skip; the rules on one page (six pictures, one line each); the tips log; the
 * tip categories and the tracker's compact mode. Same frame as the Achievements screen.
 */
public class TutorialMenuScreen extends Screen {
    private static final List<String> TABS = List.of("start", "tutorials", "rules", "tips", "settings");
    private static final int MAX_WIDTH = 480;
    private static final int TAB_H = 15;
    private static final int ROW_H = 46;
    private static final int TIP_H = 38;

    /** The six rules: a {@link RulePictures} picture, then {@code gui.arffornia.tutorial.rules.<id>} and {@code .line}. */
    private static final List<String> RULES = List.of("elevator", "goals", "delivery", "stages", "locked", "teams");

    private record Button(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    @Nullable
    private ClientboundTutorialMenuPacket data;
    private String tab;
    private double scroll;
    private final long openedAt = Util.getMillis();
    private final List<Button> buttons = new ArrayList<>();

    public TutorialMenuScreen(@Nullable ClientboundTutorialMenuPacket data, String tab) {
        super(Component.translatable("gui.arffornia.tutorial.menu.title"));
        this.data = data;
        this.tab = TABS.contains(tab) ? tab : defaultTab();
    }

    /** In a plot the player wants Skip and Leave; anywhere else, the ways to start. */
    private static String defaultTab() {
        var step = TutorialClient.INSTANCE.step();
        return step != null && step.visible() && step.inPlot() ? "tutorials" : "start";
    }

    /** Opens on a tab and asks the server for the player's tutorials. */
    public static void open(String tab) {
        Minecraft.getInstance().setScreen(new TutorialMenuScreen(null, tab));
    }

    @Override
    protected void init() {
        if (data == null) {
            TutorialClient.request(Request.OPEN_MENU, tab);
        }
        TutorialClient.report("screen_opened", "tutorial_menu");
    }

    void update(ClientboundTutorialMenuPacket packet) {
        data = packet;
        if (!packet.tab().isEmpty() && TABS.contains(packet.tab())) {
            tab = packet.tab();
        }
    }

    private int panelW() {
        return Math.min(width - 16, MAX_WIDTH);
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    private int top() {
        return 8;
    }

    private int bottom() {
        return height - 8;
    }

    private int listTop() {
        return top() + 36 + TAB_H + 6;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        buttons.clear();
        int left = left();
        int right = left + panelW();
        TutorialPaint.panel(g, left, top(), right, bottom());
        TutorialPaint.text(g, title, "display", 14, left + 10, top() + 9, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        Component sub = Component.translatable("gui.arffornia.tutorial.menu.subtitle");
        TutorialPaint.text(g, sub, "body", 7.5f, left + 10, top() + 25, TutorialPaint.MUTED, TutorialPaint.Align.LEFT);
        Component keyHint = Component.translatable("gui.arffornia.tutorial.menu.key_hint");
        float hintW = TutorialPaint.width(keyHint, "body", 7);
        TutorialPaint.text(g, keyHint, "body", 7, right - 10, top() + 12, TutorialPaint.FAINT, TutorialPaint.Align.RIGHT);
        TutorialPaint.keyCap(g, TutorialKeys.MENU.getTranslatedKeyMessage(), 6.5f, right - 14 - hintW, top() + 12, TutorialPaint.Align.RIGHT);

        int x = left + 10;
        int tabY = top() + 38;
        for (String id : TABS) {
            Component label = Component.translatable("gui.arffornia.tutorial.menu.tab." + id);
            int w = (int) TutorialPaint.width(label, "ui", 8) + 16;
            boolean on = id.equals(tab);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= tabY && mouseY < tabY + TAB_H;
            g.fill(x, tabY, x + w, tabY + TAB_H, on ? TutorialPaint.ORANGE : hover ? TutorialPaint.RIM : 0xFF2A1F2D);
            TutorialPaint.text(g, label, "ui", 8, x + w / 2f, tabY + 4, on ? 0xFF1A0900 : TutorialPaint.SOFT, TutorialPaint.Align.CENTER);
            buttons.add(new Button(x, tabY, w, TAB_H, () -> {
                tab = id;
                scroll = 0;
            }));
            x += w + 3;
        }

        int listTop = listTop();
        int listBottom = bottom() - 8;
        int firstListButton = buttons.size();
        g.enableScissor(left, listTop, right, listBottom);
        int contentH = switch (tab) {
            case "rules" -> rules(g, mouseX, mouseY, listTop - (int) scroll);
            case "tips" -> tips(g, listTop - (int) scroll);
            case "settings" -> settings(g, mouseX, mouseY, listTop - (int) scroll);
            case "start" -> start(g, mouseX, mouseY, listTop - (int) scroll);
            default -> tutorials(g, mouseX, mouseY, listTop - (int) scroll);
        };
        g.disableScissor();
        List<Button> listButtons = new ArrayList<>(buttons.subList(firstListButton, buttons.size()));
        buttons.subList(firstListButton, buttons.size()).clear();
        listButtons.stream().filter(b -> b.y() + b.h() > listTop && b.y() < listBottom).forEach(buttons::add);
        buttons.forEach(b -> GuiLint.target("button", b.x(), b.y(), b.w(), b.h(), ""));
        int maxScroll = Math.max(0, contentH - (listBottom - listTop));
        scroll = Mth.clamp(scroll, 0, maxScroll);
        if (maxScroll > 0) {
            int track = listBottom - listTop;
            int thumb = Math.max(16, track * track / (track + maxScroll));
            int thumbY = listTop + (int) ((track - thumb) * (scroll / maxScroll));
            g.fill(right - 4, thumbY, right - 2, thumbY + thumb, 0xFF6D6370);
        }
    }

    private int innerW() {
        return panelW() - 20;
    }

    private void loading(GuiGraphics g, int y) {
        float k = (Util.getMillis() % 1200) / 1200f;
        Component label = Component.translatable("gui.arffornia.tutorial.menu.loading");
        TutorialPaint.text(g, label, "body", 8, width / 2f, y + 20, TitlePainter.lerp(TutorialPaint.FAINT, TutorialPaint.SOFT, Mth.sin(k * Mth.PI)),
                TutorialPaint.Align.CENTER);
    }

    // ------------------------------------------------------------------ start

    private int start(GuiGraphics g, int mouseX, int mouseY, int y0) {
        int count = WelcomeScreen.PATHS.size();
        int gap = 6;
        int w = (innerW() - gap * (count - 1)) / count;
        float t = (Util.getMillis() - openedAt) / 1000f;
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.welcome.title"), "ui", 10, width / 2f, y0 + 2, TutorialPaint.INK,
                TutorialPaint.Align.CENTER);
        int y = y0 + 18;
        for (int i = 0; i < count; i++) {
            WelcomeScreen.Path path = WelcomeScreen.PATHS.get(i);
            int[] r = {left() + 10 + i * (w + gap), y, w, WelcomeScreen.TILE_H};
            boolean hover = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            WelcomeScreen.drawTile(g, path, r, hover, 1, t);
            buttons.add(new Button(r[0], r[1], r[2], r[3], () -> WelcomeScreen.choose(minecraft, path)));
        }
        return y + WelcomeScreen.TILE_H + 6 - y0;
    }

    // ------------------------------------------------------------------ tutorials

    private int tutorials(GuiGraphics g, int mouseX, int mouseY, int y0) {
        if (data == null) {
            loading(g, y0);
            return 0;
        }
        int x = left() + 10;
        int w = innerW();
        int y = y0;
        if (data.tutorials().isEmpty()) {
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.menu.none"), "body", 8, width / 2f, y + 20, TutorialPaint.MUTED,
                    TutorialPaint.Align.CENTER);
            return 40;
        }
        for (Row row : data.tutorials()) {
            boolean current = row.id().equals(data.current());
            drawRow(g, row, current, x, y, w, mouseX, mouseY);
            y += ROW_H + 4;
        }
        y += 4;
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.menu.friend_line"), "body", 7.5f, x, y + 4.5f, TutorialPaint.FAINT,
                TutorialPaint.Align.LEFT);
        button(g, mouseX, mouseY, x + w, y, Component.translatable("gui.arffornia.tutorial.friend.title"), false,
                () -> minecraft.setScreen(new FriendScreen()));
        return y + 20 - y0;
    }

    private void drawRow(GuiGraphics g, Row row, boolean current, int x, int y, int w, int mouseX, int mouseY) {
        boolean done = "completed".equals(row.status());
        g.fill(x, y, x + w, y + ROW_H, current ? 0xFF3A2433 : TutorialPaint.CARD);
        g.fill(x, y, x + 2, y + ROW_H, current ? TutorialPaint.HOT : done ? TutorialPaint.GREEN : TutorialPaint.RIM);
        TutorialPaint.hexPlate(g, x + 22, y + ROW_H / 2f, 30, current || !done, current ? 0.6f : 0);
        if (row.icon().isEmpty()) {
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), "strong", 12, x + 22, y + ROW_H / 2f - 6, TutorialPaint.INK,
                    TutorialPaint.Align.CENTER);
        } else {
            TutorialPaint.item(g, row.icon(), x + 22, y + ROW_H / 2f, 18);
        }
        int textX = x + 44;
        float titleW = TutorialPaint.text(g, row.title(), "ui", 10, textX, y + 7, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        if (row.isNew()) {
            Component tag = Component.translatable("gui.arffornia.tutorial.menu.new");
            float tw = TutorialPaint.width(tag, "label", 6) + 8;
            TitlePainter.roundedBar(g, textX + titleW + 5, y + 7, tw, 9, TutorialPaint.TEAL);
            TutorialPaint.text(g, tag, "label", 6, textX + titleW + 5 + tw / 2, y + 8.5f, 0xFF06201E, TutorialPaint.Align.CENTER);
        }
        Component meta = Component.translatable(row.world() ? "gui.arffornia.tutorial.menu.meta_world" : "gui.arffornia.tutorial.menu.meta",
                minutes(row.minutes()), Component.translatable("gui.arffornia.tutorial.status." + (current ? "playing" : row.status())));
        TutorialPaint.text(g, meta, "body", 7.5f, textX, y + 20, current ? TutorialPaint.PEACH : TutorialPaint.MUTED, TutorialPaint.Align.LEFT);
        boolean started = current || "paused".equals(row.status()) || "in_progress".equals(row.status());
        if (row.steps() > 0 && (started || done)) {
            int barW = 110;
            float k = done && !current ? 1 : Math.max(0, row.step() - 1) / (float) row.steps();
            TitlePainter.roundedBar(g, textX, y + 33, barW, 3, 0xFF3A2C3E);
            TitlePainter.roundedBar(g, textX, y + 33, Math.max(3, barW * k), 3, done && !current ? TutorialPaint.GREEN : TutorialPaint.ORANGE);
            Component steps = Component.translatable("gui.arffornia.tutorial.menu.steps", done && !current ? row.steps() : row.step(), row.steps());
            TutorialPaint.text(g, steps, "label", 6.5f, textX + barW + 5, y + 31, TutorialPaint.FAINT, TutorialPaint.Align.LEFT);
        }
        int bx = x + w - 8;
        if (current) {
            bx = button(g, mouseX, mouseY, bx, y + ROW_H / 2 - 8, Component.translatable("gui.arffornia.tutorial.menu.leave"), false,
                    () -> act(Request.LEAVE, ""));
            button(g, mouseX, mouseY, bx - 4, y + ROW_H / 2 - 8, Component.translatable("gui.arffornia.tutorial.menu.skip_step"), true,
                    () -> act(Request.SKIP_STEP, ""));
            return;
        }
        String action = switch (row.status()) {
            case "paused", "in_progress" -> "resume";
            case "completed" -> "replay";
            default -> "start";
        };
        bx = button(g, mouseX, mouseY, bx, y + ROW_H / 2 - 8, Component.translatable("gui.arffornia.tutorial.menu." + action), !done,
                () -> act(Request.BEGIN, row.id()));
        if (started) {
            button(g, mouseX, mouseY, bx - 4, y + ROW_H / 2 - 8, Component.translatable("gui.arffornia.tutorial.menu.skip_all"), false,
                    () -> {
                        TutorialClient.request(Request.SKIP_TUTORIAL, row.id());
                        click();
                    });
        }
    }

    private static Component minutes(float minutes) {
        return Component.translatable("gui.arffornia.tutorial.menu.minutes", String.format(Locale.ROOT, "%d", Math.max(1, Math.round(minutes))));
    }

    /** A button whose right edge is {@code right}; returns its left edge. */
    private int button(GuiGraphics g, int mouseX, int mouseY, int right, int y, Component label, boolean primary, Runnable action) {
        int w = (int) TutorialPaint.width(label, "ui", 8) + 16;
        int x = right - w;
        int h = 16;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        if (primary) {
            g.fillGradient(x, y, x + w, y + h, hover ? 0xFFFFB36B : 0xFFFF8C2E, hover ? 0xFFE86400 : 0xFFC85400);
        } else {
            g.fill(x, y, x + w, y + h, hover ? 0xFF6D5A72 : TutorialPaint.RIM);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? 0xFF3A2C3E : 0xFF1E1520);
        }
        TutorialPaint.text(g, label, "ui", 8, x + w / 2f, y + 4.5f, primary ? 0xFF1A0900 : TutorialPaint.SOFT, TutorialPaint.Align.CENTER);
        buttons.add(new Button(x, y, w, h, action));
        return x;
    }

    private void act(Request request, String arg) {
        click();
        TutorialClient.request(request, arg);
        onClose();
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    // ------------------------------------------------------------------ rules

    private int rules(GuiGraphics g, int mouseX, int mouseY, int y0) {
        int columns = panelW() >= 380 ? 3 : 2;
        int gap = 6;
        int w = (innerW() - gap * (columns - 1)) / columns;
        int h = 116;
        int pictureH = 58;
        float t = (Util.getMillis() - openedAt) / 1000f;
        for (int i = 0; i < RULES.size(); i++) {
            String rule = RULES.get(i);
            int x = left() + 10 + (i % columns) * (w + gap);
            int y = y0 + (i / columns) * (h + gap);
            float appear = TutorialPaint.easeOut((t - i * 0.06f) / 0.35f);
            var pose = g.pose();
            pose.pushPose();
            pose.translate(0, (1 - appear) * 8, 0);
            g.fill(x, y, x + w, y + h, TutorialPaint.CARD);
            Optional<ResourceLocation> scene = RulePictures.scene(rule).filter(id -> ArfforniaPonder.available());
            boolean hover = scene.isPresent() && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + pictureH;
            g.fillGradient(x, y, x + w, y + pictureH, hover ? 0xFF4A3A52 : 0xFF3A2C42, 0xFF1C1520);
            g.fill(x, y + pictureH - 1, x + w, y + pictureH, 0xFF4A3550);
            RulePictures.draw(g, rule, x, y, w, pictureH, t * 20);
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.rules.number", i + 1), "display", 22, x + w - 6, y + 3, 0x30FFFFFF,
                    TutorialPaint.Align.RIGHT);
            String key = "gui.arffornia.tutorial.rules." + rule;
            TutorialPaint.text(g, Component.translatable(key), "ui", 9.5f, x + 7, y + pictureH + 5, TutorialPaint.INK, TutorialPaint.Align.LEFT);
            List<FormattedText> lines = TutorialPaint.wrap(KeyText.expand(Component.translatable(key + ".line")), "body", 7.5f, w - 14, 4);
            TutorialPaint.lines(g, lines, 7.5f, 9, x + 7, y + pictureH + 19, TutorialPaint.SOFT, TutorialPaint.Align.LEFT);
            if (hover) {
                Component watch = Component.translatable("gui.arffornia.tutorial.rules.watch");
                float ww = TutorialPaint.width(watch, "ui", 7.5f) + 10;
                pose.translate(0, 0, 400);
                g.fill(x + 4, y + 4, x + 4 + (int) ww, y + 17, 0xE0FF8C2E);
                TutorialPaint.text(g, watch, "ui", 7.5f, x + 9, y + 7, 0xFF1A0900, TutorialPaint.Align.LEFT);
            }
            pose.popPose();
            scene.ifPresent(id -> buttons.add(new Button(x, y, w, pictureH, () -> {
                click();
                ArfforniaPonder.openScene(id.toString());
            })));
        }
        int rows = (RULES.size() + columns - 1) / columns;
        int y = y0 + rows * (h + gap) + 4;
        Component cta = Component.translatable("gui.arffornia.tutorial.rules.tour");
        int right = left() + 10 + innerW();
        button(g, mouseX, mouseY, right, y, cta, true, () -> act(Request.BEGIN, "arffornia:new_player"));
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.rules.guide"), "body", 7.5f, left() + 10, y + 4.5f, TutorialPaint.FAINT,
                TutorialPaint.Align.LEFT);
        return y + 20 - y0;
    }

    // ------------------------------------------------------------------ tips log

    private int tips(GuiGraphics g, int y0) {
        if (data == null) {
            loading(g, y0);
            return 0;
        }
        if (data.tips().isEmpty()) {
            List<FormattedText> lines = TutorialPaint.wrap(Component.translatable("gui.arffornia.tutorial.tips.empty"), "body", 8, innerW() - 40, 3);
            TutorialPaint.hexPlate(g, width / 2f, y0 + 30, 34, false, 0);
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), "strong", 13, width / 2f, y0 + 23.5f, TutorialPaint.MUTED,
                    TutorialPaint.Align.CENTER);
            TutorialPaint.lines(g, lines, 8, 10, width / 2f, y0 + 56, TutorialPaint.MUTED, TutorialPaint.Align.CENTER);
            return 90;
        }
        int x = left() + 10;
        int w = innerW();
        int y = y0;
        for (Tip tip : data.tips()) {
            List<FormattedText> text = TutorialPaint.wrap(KeyText.expand(tip.text()), "ui", 8.5f, w - 110, 2);
            List<FormattedText> hint = tip.hint().getString().isEmpty() ? List.of()
                    : TutorialPaint.wrap(KeyText.expand(tip.hint()), "body", 7.5f, w - 110, 2);
            int h = Math.max(TIP_H, 10 + text.size() * 10 + hint.size() * 9 + 6);
            g.fill(x, y, x + w, y + h, TutorialPaint.CARD);
            g.fill(x, y, x + 2, y + h, TutorialPaint.HOT);
            TutorialPaint.hexPlate(g, x + 20, y + h / 2f, 26, true, 0);
            if (tip.icon().isEmpty()) {
                TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), "strong", 11, x + 20, y + h / 2f - 5.5f, TutorialPaint.INK,
                        TutorialPaint.Align.CENTER);
            } else {
                TutorialPaint.item(g, tip.icon(), x + 20, y + h / 2f, 16);
            }
            float ty = y + 7;
            ty += TutorialPaint.lines(g, text, 8.5f, 10, x + 40, ty, TutorialPaint.INK, TutorialPaint.Align.LEFT);
            TutorialPaint.lines(g, hint, 7.5f, 9, x + 40, ty, TutorialPaint.MUTED, TutorialPaint.Align.LEFT);
            Component category = Component.translatable("gui.arffornia.tutorial.category." + tip.category());
            float cw = TutorialPaint.width(category, "label", 6.5f) + 10;
            TitlePainter.roundedBar(g, x + w - 8 - cw, y + 7, cw, 10, 0xFF3A2C3E);
            TutorialPaint.text(g, category, "label", 6.5f, x + w - 8 - cw / 2, y + 9, TutorialPaint.PEACH, TutorialPaint.Align.CENTER);
            y += h + 4;
        }
        return y - y0;
    }

    // ------------------------------------------------------------------ settings

    private int settings(GuiGraphics g, int mouseX, int mouseY, int y0) {
        int x = left() + 10;
        int w = innerW();
        int y = y0 + 4;
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.settings.categories"), "label", 7.5f, x, y, TutorialPaint.PEACH,
                TutorialPaint.Align.LEFT);
        y += 12;
        if (data == null) {
            loading(g, y);
            y += 40;
        } else {
            for (ClientboundTutorialMenuPacket.Category category : data.categories()) {
                y = toggle(g, mouseX, mouseY, x, y, w, Component.translatable("gui.arffornia.tutorial.category." + category.id()),
                        Component.translatable("gui.arffornia.tutorial.category." + category.id() + ".line"), category.on(),
                        () -> TutorialClient.request(category.on() ? Request.TIPS_OFF : Request.TIPS_ON, category.id()));
            }
        }
        y += 6;
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.settings.tracker"), "label", 7.5f, x, y, TutorialPaint.PEACH,
                TutorialPaint.Align.LEFT);
        y += 12;
        boolean compact = ClientConfig.TUTORIAL_COMPACT.get();
        y = toggle(g, mouseX, mouseY, x, y, w, Component.translatable("gui.arffornia.tutorial.settings.compact"),
                Component.translatable("gui.arffornia.tutorial.settings.compact.line", KeyText.bracket(TutorialKeys.HINT.getTranslatedKeyMessage())), compact,
                () -> ClientConfig.TUTORIAL_COMPACT.set(!compact));
        y += 6;
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.settings.keys"), "label", 7.5f, x, y, TutorialPaint.PEACH,
                TutorialPaint.Align.LEFT);
        y += 14;
        y = keyLine(g, x, y, TutorialKeys.MENU.getTranslatedKeyMessage(), Component.translatable("key.arffornia.tutorial_menu"));
        y = keyLine(g, x, y, TutorialKeys.HINT.getTranslatedKeyMessage(), Component.translatable("gui.arffornia.tutorial.settings.hint_key"));
        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.settings.rebind"), "body", 7, x, y + 2, TutorialPaint.FAINT,
                TutorialPaint.Align.LEFT);
        return y + 14 - y0;
    }

    private int keyLine(GuiGraphics g, int x, int y, Component key, Component label) {
        float cap = TutorialPaint.keyCap(g, key, 7, x, y, TutorialPaint.Align.LEFT);
        TutorialPaint.text(g, label, "body", 8, x + cap + 6, y - 0.5f, TutorialPaint.SOFT, TutorialPaint.Align.LEFT);
        return y + 15;
    }

    private int toggle(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, Component label, Component line, boolean on, Runnable action) {
        int h = 30;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF35283A : TutorialPaint.CARD);
        TutorialPaint.text(g, label, "ui", 9, x + 8, y + 6, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        List<FormattedText> lines = TutorialPaint.wrap(line, "body", 7, w - 60, 1);
        TutorialPaint.lines(g, lines, 7, 9, x + 8, y + 18, TutorialPaint.MUTED, TutorialPaint.Align.LEFT);
        float sx = x + w - 34;
        float sy = y + h / 2f - 6;
        TitlePainter.roundedBar(g, sx, sy, 24, 12, on ? TutorialPaint.ORANGE : 0xFF3A2C3E);
        TitlePainter.disc(g, on ? sx + 18 : sx + 6, sy + 6, 4.5f, TutorialPaint.INK, TutorialPaint.INK);
        buttons.add(new Button(x, y, w, h, () -> {
            click();
            action.run();
        }));
        return y + h + 4;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Button b : List.copyOf(buttons)) {
                if (b.contains(mouseX, mouseY)) {
                    b.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - scrollY * 20);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (TutorialKeys.MENU.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** For the screenshot harness. */
    void showTab(String id) {
        tab = id;
        scroll = 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
