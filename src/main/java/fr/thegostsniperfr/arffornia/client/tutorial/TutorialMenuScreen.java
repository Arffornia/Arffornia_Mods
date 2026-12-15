package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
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
public class TutorialMenuScreen extends FitScreen {
    private static final List<String> TABS = List.of("start", "tutorials", "rules", "tips", "settings");
    private static final int MAX_WIDTH = 480;
    private static final int TAB_H = ArfKit.TAB_H;
    private static final int ROW_H = 48;
    private static final int TIP_H = 40;
    private static final int PAD = 12;
    /** The narrowest panel that keeps every tab, title, meta line and button whole in French. */
    private static final int NATURAL_WIDTH = 424;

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
    private int contentHeight = Integer.MAX_VALUE / 2;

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
    protected int naturalWidth() {
        return Math.max(NATURAL_WIDTH, tabsWidth() + 2 * PAD + 16);
    }

    private static int tabsWidth() {
        int tabsW = 4 * (TABS.size() - 1);
        for (String id : TABS) {
            tabsW += ArfKit.tabWidth(Component.translatable("gui.arffornia.tutorial.menu.tab." + id));
        }
        return tabsW;
    }

    @Override
    protected int naturalHeight() {
        return 240;
    }

    @Override
    protected int contentHeight() {
        return contentHeight >= Integer.MAX_VALUE / 4 ? 0 : listTop() + contentHeight + 12 + 8;
    }

    @Override
    protected void init() {
        fitInit();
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

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), panelW(), bottom() - top());
    }

    private int panelW() {
        return Math.min(width - 16, Math.max(MAX_WIDTH, tabsWidth() + 2 * PAD));
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    private int top() {
        return 8;
    }

    /** The panel ends under its content, so a short tab leaves no empty half panel. */
    private int bottom() {
        return Math.min(height - 8, listTop() + contentHeight + 12);
    }

    private int listTop() {
        return top() + 40 + TAB_H + 8;
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        buttons.clear();
        int left = left();
        int right = left + panelW();
        ArfKit.panel(g, left, top(), panelW(), bottom() - top());
        Component keyHint = Component.translatable("gui.arffornia.tutorial.menu.key_hint");
        Component menuKey = TutorialKeys.MENU.getTranslatedKeyMessage();
        float hintW = ArfKit.width(keyHint, ArfKit.Font.BODY, ArfKit.CAPTION);
        int capW = ArfKit.keyCapWidth(menuKey);
        ArfKit.header(g, left + PAD, top() + 8, (int) (panelW() - 3 * PAD - hintW - capW - 4), panelW() - 2 * PAD, title,
                Component.translatable("gui.arffornia.tutorial.menu.subtitle"));
        ArfKit.text(g, keyHint, ArfKit.Font.BODY, ArfKit.CAPTION, right - PAD, top() + 12, ArfTokens.TEXT_MUTED, TutorialPaint.Align.RIGHT);
        ArfKit.keyCap(g, menuKey, (int) (right - PAD - hintW - 4 - capW), top() + 10);

        int x = left + PAD;
        int tabY = top() + 40;
        ArfKit.tabRule(g, x, tabY, panelW() - 2 * PAD);
        int tabsW = tabsWidth();
        boolean squeeze = tabsW > panelW() - 2 * PAD;
        int squeezedW = (panelW() - 2 * PAD - 4 * (TABS.size() - 1)) / TABS.size();
        for (String id : TABS) {
            Component label = Component.translatable("gui.arffornia.tutorial.menu.tab." + id);
            int w = squeeze ? squeezedW : ArfKit.tabWidth(label);
            boolean on = id.equals(tab);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= tabY && mouseY < tabY + TAB_H;
            ArfKit.tab(g, x, tabY, w, label, on, hover);
            buttons.add(new Button(x, tabY, w, TAB_H, () -> {
                tab = id;
                scroll = 0;
            }));
            x += w + 4;
        }

        int listTop = listTop();
        int listBottom = height - 8 - 12;
        int firstListButton = buttons.size();
        ArfKit.scissor(g, left, listTop, right, listBottom);
        int contentH = switch (tab) {
            case "rules" -> rules(g, mouseX, mouseY, listTop - (int) scroll);
            case "tips" -> tips(g, listTop - (int) scroll);
            case "settings" -> settings(g, mouseX, mouseY, listTop - (int) scroll);
            case "start" -> start(g, mouseX, mouseY, listTop - (int) scroll);
            default -> tutorials(g, mouseX, mouseY, listTop - (int) scroll);
        };
        g.disableScissor();
        contentHeight = contentH;
        listBottom = bottom() - 12;
        final int visibleBottom = listBottom;
        List<Button> listButtons = new ArrayList<>(buttons.subList(firstListButton, buttons.size()));
        buttons.subList(firstListButton, buttons.size()).clear();
        listButtons.stream().filter(b -> b.y() + b.h() > listTop && b.y() < visibleBottom).forEach(buttons::add);
        buttons.forEach(b -> GuiLint.target(g, "button", b.x(), b.y(), b.w(), b.h(), ""));
        GuiLint.viewport(g, left, listTop, right - left, listBottom - listTop, contentH);
        int maxScroll = Math.max(0, contentH - (listBottom - listTop));
        scroll = Mth.clamp(scroll, 0, maxScroll);
        if (maxScroll > 0) {
            int track = listBottom - listTop;
            int thumb = Math.max(16, track * track / (track + maxScroll));
            int thumbY = listTop + (int) ((track - thumb) * (scroll / maxScroll));
            g.fill(right - 4, thumbY, right - 2, thumbY + thumb, ArfKit.CONTROL_BORDER);
        }
    }

    private int innerW() {
        return panelW() - 2 * PAD;
    }

    private void loading(GuiGraphics g, int y) {
        float k = (Util.getMillis() % 1200) / 1200f;
        Component label = Component.translatable("gui.arffornia.tutorial.menu.loading");
        ArfKit.text(g, label, ArfKit.Font.BODY, ArfKit.BODY, width / 2f, y + 20, TitlePainter.lerp(ArfTokens.TEXT_MUTED, ArfTokens.TEXT, Mth.sin(k * Mth.PI)),
                TutorialPaint.Align.CENTER);
    }

    // ------------------------------------------------------------------ start

    private int start(GuiGraphics g, int mouseX, int mouseY, int y0) {
        int count = WelcomeScreen.PATHS.size();
        int gap = 8;
        int w = (innerW() - gap * (count - 1)) / count;
        float t = (Util.getMillis() - openedAt) / 1000f;
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.welcome.title"), ArfKit.Font.UI, ArfKit.TITLE, width / 2f, y0 + 2, ArfTokens.TEXT,
                TutorialPaint.Align.CENTER);
        int y = y0 + 20;
        for (int i = 0; i < count; i++) {
            WelcomeScreen.Path path = WelcomeScreen.PATHS.get(i);
            int[] r = {left() + PAD + i * (w + gap), y, w, WelcomeScreen.tileHeight(w)};
            boolean hover = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            WelcomeScreen.drawTile(g, path, r, hover, 1, t);
            buttons.add(new Button(r[0], r[1], r[2], r[3], () -> WelcomeScreen.choose(minecraft, path)));
        }
        y += WelcomeScreen.tileHeight(w) + 8;
        Component again = Component.translatable("gui.arffornia.tutorial.menu.welcome_again");
        button(g, mouseX, mouseY, (width + ArfKit.buttonWidth(again)) / 2, y, again, ArfKit.Variant.SECONDARY, () -> minecraft.setScreen(new WelcomeScreen()));
        return y + ArfKit.BUTTON_H + 4 - y0;
    }

    // ------------------------------------------------------------------ tutorials

    private int tutorials(GuiGraphics g, int mouseX, int mouseY, int y0) {
        if (data == null) {
            loading(g, y0);
            return 40;
        }
        int x = left() + PAD;
        int w = innerW();
        int y = y0;
        if (data.tutorials().isEmpty()) {
            ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.menu.none"), ArfKit.Font.BODY, ArfKit.BODY, width / 2f, y + 20,
                    ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
            return 40;
        }
        for (Row row : data.tutorials()) {
            boolean current = row.id().equals(data.current());
            y += drawRow(g, row, current, x, y, w, mouseX, mouseY) + 4;
        }
        y += 4;
        Component join = Component.translatable("gui.arffornia.tutorial.friend.title");
        int joinW = ArfKit.buttonWidth(join);
        ArfKit.centredText(g, ArfKit.fit(Component.translatable("gui.arffornia.tutorial.menu.friend_line"), ArfKit.Font.BODY, ArfKit.CAPTION, w - joinW - 8),
                ArfKit.Font.BODY, ArfKit.CAPTION, x, y, ArfKit.BUTTON_H, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        button(g, mouseX, mouseY, x + w, y, join, ArfKit.Variant.SECONDARY, () -> minecraft.setScreen(new FriendScreen()));
        return y + ArfKit.BUTTON_H - y0;
    }

    /** Draws one tutorial row and returns its height: the meta line wraps rather than being cut. */
    private int drawRow(GuiGraphics g, Row row, boolean current, int x, int y, int w, int mouseX, int mouseY) {
        boolean done = "completed".equals(row.status());
        String action = current ? "" : switch (row.status()) {
            case "paused", "in_progress" -> "resume";
            case "completed" -> "replay";
            default -> "start";
        };
        boolean started = current || "paused".equals(row.status()) || "in_progress".equals(row.status());
        List<Component> labels = new ArrayList<>();
        if (current) {
            labels.add(Component.translatable("gui.arffornia.tutorial.menu.leave"));
            labels.add(Component.translatable("gui.arffornia.tutorial.menu.skip_step"));
        } else {
            labels.add(Component.translatable("gui.arffornia.tutorial.menu." + action));
            if (started) {
                labels.add(Component.translatable("gui.arffornia.tutorial.menu.skip_all"));
            }
        }
        List<Component> rewind = current ? rewindLabels(row) : List.of();
        int buttonsW = labels.stream().mapToInt(ArfKit::buttonWidth).sum() + 4 * (labels.size() - 1);
        int textX = x + 48;
        int textW = x + w - PAD - buttonsW - 8 - textX;
        Component meta = Component.translatable(row.world() ? "gui.arffornia.tutorial.menu.meta_world" : "gui.arffornia.tutorial.menu.meta",
                minutes(row.minutes()), Component.translatable("gui.arffornia.tutorial.status." + (current ? "playing" : row.status())));
        List<FormattedText> metaLines = ArfKit.wrap(meta, ArfKit.Font.BODY, ArfKit.CAPTION, textW, 2);
        boolean hasSteps = row.steps() > 0 && (started || done);
        int head = Math.max(ROW_H, ArfKit.snap(27 + metaLines.size() * 11 + (hasSteps ? 13 : 0)));
        int h = current ? head + ArfKit.BUTTON_H + 8 : head;

        ArfKit.card(g, x, y, w, h, false, current ? ArfTokens.ACCENT : done ? ArfTokens.SECOND : 0);
        TutorialPaint.hexPlate(g, x + 24, y + head / 2f, 32, current || !done, current ? 0.6f : 0);
        if (row.icon().isEmpty()) {
            ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.TITLE, x + 24, y + head / 2f - 6,
                    ArfTokens.TEXT, TutorialPaint.Align.CENTER);
        } else {
            TutorialPaint.item(g, row.icon(), x + 24, y + head / 2f, 16);
        }
        int bx = x + w - PAD;
        int by = y + (head - ArfKit.BUTTON_H) / 2;
        if (current) {
            bx = button(g, mouseX, mouseY, bx, by, labels.get(0), ArfKit.Variant.SECONDARY, () -> act(Request.LEAVE, ""));
            button(g, mouseX, mouseY, bx - 4, by, labels.get(1), ArfKit.Variant.PRIMARY, () -> act(Request.SKIP_STEP, ""));
            int rx = x + w - PAD;
            int bottomY = y + head;
            rx = button(g, mouseX, mouseY, rx, bottomY, rewind.get(0), ArfKit.Variant.GHOST, true,
                    () -> RestartConfirm.open(this, row.title(), data.inPlot()));
            rx = button(g, mouseX, mouseY, rx - 4, bottomY, rewind.get(1), ArfKit.Variant.SECONDARY, row.step() > 1, () -> act(Request.PREVIOUS_STEP, ""));
            if (rewind.size() > 2) {
                button(g, mouseX, mouseY, rx - 4, bottomY, rewind.get(2), ArfKit.Variant.SECONDARY, true, () -> act(Request.PREVIEW, ""));
            }
        } else {
            bx = button(g, mouseX, mouseY, bx, by, labels.get(0), done ? ArfKit.Variant.SECONDARY : ArfKit.Variant.PRIMARY,
                    () -> act(Request.BEGIN, row.id()));
            if (started) {
                button(g, mouseX, mouseY, bx - 4, by, labels.get(1), ArfKit.Variant.GHOST, () -> {
                    TutorialClient.request(Request.SKIP_TUTORIAL, row.id());
                    click();
                });
            }
        }
        Component tag = Component.translatable("gui.arffornia.tutorial.menu.new");
        boolean showNew = row.isNew() && !done;
        int tagW = showNew ? ArfKit.snap(ArfKit.width(tag, ArfKit.Font.LABEL, ArfKit.CAPTION) + 12) + 4 : 0;
        float titleW = ArfKit.text(g, ArfKit.fit(row.title(), ArfKit.Font.UI, ArfKit.TITLE, textW - tagW), ArfKit.Font.UI, ArfKit.TITLE, textX, y + 6,
                ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        if (showNew) {
            ArfKit.badge(g, tag, (int) Math.ceil(textX + titleW + 4), y + 6, ArfTokens.SECOND);
        }
        float ty = y + 21 + ArfKit.lines(g, metaLines, ArfKit.CAPTION, 11, textX, y + 21, current ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED);
        if (hasSteps) {
            Component steps = Component.translatable("gui.arffornia.tutorial.menu.steps", done && !current ? row.steps() : row.step(), row.steps());
            float stepsW = ArfKit.width(steps, ArfKit.Font.LABEL, ArfKit.CAPTION);
            int barW = (int) Math.min(112, textW - stepsW - 6);
            float k = done && !current ? 1 : Math.max(0, row.step() - 1) / (float) row.steps();
            if (barW >= 24) {
                ArfKit.progress(g, textX, (int) ty + 3, barW, 6, k);
                ArfKit.text(g, steps, ArfKit.Font.LABEL, ArfKit.CAPTION, textX + barW + 6, ty + 1, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
            } else {
                ArfKit.text(g, steps, ArfKit.Font.LABEL, ArfKit.CAPTION, textX, ty + 1, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
            }
        }
        return h;
    }

    private static Component minutes(float minutes) {
        return Component.translatable("gui.arffornia.tutorial.menu.minutes", String.format(Locale.ROOT, "%d", Math.max(1, Math.round(minutes))));
    }

    /** A button whose right edge is {@code right}; returns its left edge. */
    private int button(GuiGraphics g, int mouseX, int mouseY, int right, int y, Component label, ArfKit.Variant variant, Runnable action) {
        return button(g, mouseX, mouseY, right, y, label, variant, true, action);
    }

    private int button(GuiGraphics g, int mouseX, int mouseY, int right, int y, Component label, ArfKit.Variant variant, boolean active, Runnable action) {
        int w = ArfKit.buttonWidth(label);
        int x = right - w;
        int h = ArfKit.BUTTON_H;
        boolean hover = active && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        ArfKit.button(g, x, y, w, h, label, variant, hover, active);
        if (active) {
            buttons.add(new Button(x, y, w, h, action));
        }
        return x;
    }

    /** Restart, Previous step and, in the tour's plot, Watch the preview: right to left on a line under the current row's text. */
    private List<Component> rewindLabels(Row row) {
        List<Component> rewind = new ArrayList<>(List.of(Component.translatable("gui.arffornia.tutorial.menu.restart"),
                Component.translatable("gui.arffornia.tutorial.menu.previous_step")));
        if (row.preview() && data != null && data.inPlot()) {
            rewind.add(Component.translatable("gui.arffornia.tutorial.menu.preview"));
        }
        return rewind;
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
        int gap = 8;
        int w = (innerW() - gap * (columns - 1)) / columns;
        int h = 124;
        int pictureH = 58;
        float t = (Util.getMillis() - openedAt) / 1000f;
        for (int i = 0; i < RULES.size(); i++) {
            String rule = RULES.get(i);
            int x = left() + PAD + (i % columns) * (w + gap);
            int y = y0 + (i / columns) * (h + gap);
            float appear = TutorialPaint.easeOut((t - i * 0.06f) / 0.35f);
            var pose = g.pose();
            pose.pushPose();
            pose.translate(0, (1 - appear) * 8, 0);
            ArfKit.card(g, x, y, w, h, false, 0);
            Optional<ResourceLocation> scene = RulePictures.scene(rule).filter(id -> ArfforniaPonder.available());
            boolean hover = scene.isPresent() && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + pictureH;
            g.fillGradient(x + 1, y + 1, x + w - 1, y + pictureH, hover ? ArfTokens.PLUM_700 : ArfTokens.PLUM_800, ArfTokens.PLUM_900);
            g.fill(x + 1, y + pictureH - 1, x + w - 1, y + pictureH, ArfTokens.BORDER);
            RulePictures.draw(g, rule, x, y, w, pictureH, t * 20);
            ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.rules.number", i + 1), ArfKit.Font.DISPLAY, ArfKit.TITLE, x + w - 8, y + 4,
                    ArfTokens.TEXT_MUTED, TutorialPaint.Align.RIGHT);
            String key = "gui.arffornia.tutorial.rules." + rule;
            ArfKit.text(g, ArfKit.fit(Component.translatable(key), ArfKit.Font.UI, ArfKit.BODY, w - 16), ArfKit.Font.UI, ArfKit.BODY, x + 8,
                    y + pictureH + 4, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            List<FormattedText> lines = ArfKit.wrap(KeyText.expand(Component.translatable(key + ".line")), ArfKit.Font.BODY, ArfKit.CAPTION, w - 16, 4);
            ArfKit.lines(g, lines, ArfKit.CAPTION, 11, x + 8, y + pictureH + 18, ArfTokens.PLUM_200);
            if (hover) {
                Component watch = Component.translatable("gui.arffornia.tutorial.rules.watch");
                pose.translate(0, 0, 400);
                ArfKit.badge(g, watch, x + 4, y + 4, ArfTokens.ACCENT);
            }
            pose.popPose();
            scene.ifPresent(id -> buttons.add(new Button(x, y, w, pictureH, () -> {
                click();
                ArfforniaPonder.openScene(id.toString());
            })));
        }
        int rows = (RULES.size() + columns - 1) / columns;
        int y = y0 + rows * (h + gap);
        Component cta = Component.translatable("gui.arffornia.tutorial.rules.tour");
        int right = left() + PAD + innerW();
        int ctaX = button(g, mouseX, mouseY, right, y, cta, ArfKit.Variant.PRIMARY, () -> act(Request.BEGIN, "arffornia:new_player"));
        ArfKit.centredText(g, ArfKit.fit(Component.translatable("gui.arffornia.tutorial.rules.guide"), ArfKit.Font.BODY, ArfKit.CAPTION,
                ctaX - 8 - left() - PAD), ArfKit.Font.BODY, ArfKit.CAPTION, left() + PAD, y, ArfKit.BUTTON_H, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        return y + ArfKit.BUTTON_H - y0;
    }

    // ------------------------------------------------------------------ tips log

    private int tips(GuiGraphics g, int y0) {
        if (data == null) {
            loading(g, y0);
            return 0;
        }
        if (data.tips().isEmpty()) {
            List<FormattedText> lines = ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.tips.empty"), ArfKit.Font.BODY, ArfKit.BODY, innerW() - 40, 3);
            TutorialPaint.hexPlate(g, width / 2f, y0 + 30, 34, false, 0);
            ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.TITLE, width / 2f, y0 + 24, ArfTokens.TEXT_MUTED,
                    TutorialPaint.Align.CENTER);
            TutorialPaint.lines(g, lines, ArfKit.BODY, 12, width / 2f, y0 + 56, ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
            return 90;
        }
        int x = left() + PAD;
        int w = innerW();
        int y = y0;
        for (Tip tip : data.tips()) {
            Component category = Component.translatable("gui.arffornia.tutorial.category." + tip.category());
            int textW = w - 48 - ArfKit.snap(ArfKit.width(category, ArfKit.Font.LABEL, ArfKit.CAPTION) + 12) - 16;
            List<FormattedText> text = ArfKit.wrap(KeyText.expand(tip.text()), ArfKit.Font.UI, ArfKit.BODY, textW, 2);
            List<FormattedText> hint = tip.hint().getString().isEmpty() ? List.of()
                    : ArfKit.wrap(KeyText.expand(tip.hint()), ArfKit.Font.BODY, ArfKit.CAPTION, textW, 2);
            int h = Math.max(TIP_H, 8 + text.size() * 12 + hint.size() * 11 + 8);
            ArfKit.card(g, x, y, w, h, false, ArfTokens.ACCENT);
            TutorialPaint.hexPlate(g, x + 22, y + h / 2f, 28, true, 0);
            if (tip.icon().isEmpty()) {
                ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.TITLE, x + 22, y + h / 2f - 6,
                        ArfTokens.TEXT, TutorialPaint.Align.CENTER);
            } else {
                TutorialPaint.item(g, tip.icon(), x + 22, y + h / 2f, 16);
            }
            float ty = y + 8;
            ty += ArfKit.lines(g, text, ArfKit.BODY, 12, x + 44, ty, ArfTokens.TEXT);
            ArfKit.lines(g, hint, ArfKit.CAPTION, 11, x + 44, ty, ArfTokens.TEXT_MUTED);
            int cw = ArfKit.snap(ArfKit.width(category, ArfKit.Font.LABEL, ArfKit.CAPTION) + 12);
            ArfKit.badge(g, category, x + w - 8 - cw, y + 8, ArfTokens.PLUM_300);
            y += h + 4;
        }
        return y - y0;
    }

    // ------------------------------------------------------------------ settings

    private int settings(GuiGraphics g, int mouseX, int mouseY, int y0) {
        int x = left() + PAD;
        int w = innerW();
        int y = y0 + 4;
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.settings.categories"), ArfKit.Font.LABEL, ArfKit.CAPTION, x, y, ArfTokens.ACCENT_TEXT,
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
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.settings.tracker"), ArfKit.Font.LABEL, ArfKit.CAPTION, x, y, ArfTokens.ACCENT_TEXT,
                TutorialPaint.Align.LEFT);
        y += 12;
        boolean compact = ClientConfig.TUTORIAL_COMPACT.get();
        y = toggle(g, mouseX, mouseY, x, y, w, Component.translatable("gui.arffornia.tutorial.settings.compact"),
                Component.translatable("gui.arffornia.tutorial.settings.compact.line", KeyText.bracket(TutorialKeys.HINT.getTranslatedKeyMessage())), compact,
                () -> ClientConfig.TUTORIAL_COMPACT.set(!compact));
        y += 6;
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.settings.keys"), ArfKit.Font.LABEL, ArfKit.CAPTION, x, y, ArfTokens.ACCENT_TEXT,
                TutorialPaint.Align.LEFT);
        y += 14;
        y = keyLine(g, x, y, TutorialKeys.MENU.getTranslatedKeyMessage(), Component.translatable("key.arffornia.tutorial_menu"));
        y = keyLine(g, x, y, TutorialKeys.HINT.getTranslatedKeyMessage(), Component.translatable("gui.arffornia.tutorial.settings.hint_key"));
        ArfKit.text(g, ArfKit.fit(Component.translatable("gui.arffornia.tutorial.settings.rebind"), ArfKit.Font.BODY, ArfKit.CAPTION, w), ArfKit.Font.BODY,
                ArfKit.CAPTION, x, y + 2, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        return y + 14 - y0;
    }

    private int keyLine(GuiGraphics g, int x, int y, Component key, Component label) {
        int cap = ArfKit.keyCap(g, key, x, y);
        ArfKit.centredText(g, label, ArfKit.Font.BODY, ArfKit.BODY, x + cap + 8, y, 12, ArfTokens.PLUM_200, TutorialPaint.Align.LEFT);
        return y + 16;
    }

    private int toggle(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, Component label, Component line, boolean on, Runnable action) {
        int h = 32;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        ArfKit.card(g, x, y, w, h, hover, 0);
        ArfKit.text(g, ArfKit.fit(label, ArfKit.Font.UI, ArfKit.BODY, w - 56), ArfKit.Font.UI, ArfKit.BODY, x + 8, y + 5, ArfTokens.TEXT,
                TutorialPaint.Align.LEFT);
        ArfKit.lines(g, ArfKit.wrap(line, ArfKit.Font.BODY, ArfKit.CAPTION, w - 56, 1), ArfKit.CAPTION, 11, x + 8, y + 18, ArfTokens.TEXT_MUTED);
        float sx = x + w - 36;
        float sy = y + h / 2f - 6;
        TitlePainter.roundedBar(g, sx, sy, 24, 12, on ? ArfTokens.ACCENT : ArfKit.CONTROL_BORDER);
        TitlePainter.disc(g, on ? sx + 18 : sx + 6, sy + 6, 4.5f, ArfTokens.TEXT, ArfTokens.TEXT);
        buttons.add(new Button(x, y, w, h, () -> {
            click();
            action.run();
        }));
        return y + h + 4;
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Button b : List.copyOf(buttons)) {
                if (b.contains(mouseX, mouseY)) {
                    b.action().run();
                    return true;
                }
            }
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean fitScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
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
