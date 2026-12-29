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
 * The tutorial menu of spec 023 ({@code /tutorial}, the menu key, the chip): a header button that reopens the welcome card, so
 * closing the card loses nothing; the tutorials with their length and
 * status and Start, Resume, Replay or Skip; the rules on one page (six pictures, one line each); the tips log; the
 * tip categories and the tracker's compact mode. Same frame as the Achievements screen.
 */
public class TutorialMenuScreen extends FitScreen {
    private static final List<String> TABS = List.of("tutorials", "rules", "tips", "settings");
    private static final int TAB_H = 16;
    private static final int ROW_H = 40;
    private static final int TIP_H = 32;
    private static final int PAD = 10;
    private static final int BUTTON_H = 18;
    /** The narrowest panel that keeps every tab, title, meta line and button whole in French. */
    private static final int NATURAL_WIDTH = 411;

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
    @Nullable
    private Component disabledTooltip;
    private int contentHeight = Integer.MAX_VALUE / 2;
    private int anchoredTop = -1;
    /** Whether {@link #contentHeight} is that of the rows, and not of the line shown while they load. */
    private boolean isMeasured;

    public TutorialMenuScreen(@Nullable ClientboundTutorialMenuPacket data, String tab) {
        super(Component.translatable("gui.arffornia.tutorial.menu.title"));
        this.data = data;
        this.tab = TABS.contains(tab) ? tab : "tutorials";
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
        int tabsW = 3 * (TABS.size() - 1);
        for (String id : TABS) {
            tabsW += BrandPaint.chipWidth(Component.translatable("gui.arffornia.tutorial.menu.tab." + id));
        }
        return tabsW;
    }

    /** The large layout of the mockup: logo 30 px, the lead line under the title. */
    private boolean wide() {
        return width >= 592;
    }

    @Override
    protected int naturalHeight() {
        return 240;
    }

    @Override
    protected int contentHeight() {
        return contentHeight >= Integer.MAX_VALUE / 4 ? 0 : 8 + listOffset() + contentHeight + 12 + 8;
    }

    @Override
    protected void init() {
        anchoredTop = -1;
        fitInit();
        if (data == null) {
            TutorialClient.request(Request.OPEN_MENU, tab);
        }
        TutorialClient.report("screen_opened", "tutorial_menu");
    }

    public void update(ClientboundTutorialMenuPacket packet) {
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
        return Math.min(width - 16, Math.max(wide() ? 560 : NATURAL_WIDTH, tabsWidth() + 2 * PAD));
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    /**
     * The panel is centred on the first tab's height once its rows are in, then stays put: tabs and the header do not
     * jump when another tab is shorter or taller. A taller tab grows the panel downwards and scrolls.
     */
    private int top() {
        int centred = Math.max(8, (height - panelH()) / 2);
        if (anchoredTop < 0 && isMeasured) {
            anchoredTop = centred;
        }
        return anchoredTop >= 0 ? anchoredTop : centred;
    }

    private int panelH() {
        return (int) Math.min(height - 16L, (long) listOffset() + contentHeight + 12);
    }

    /** The panel ends under its content, so a short tab leaves no empty half panel. */
    private int bottom() {
        return (int) Math.min(height - 8L, (long) top() + listOffset() + contentHeight + 12);
    }

    private int tabOffset() {
        return wide() ? 12 + 30 + 8 + 12 + 8 : 8 + 22 + 6;
    }

    private int listOffset() {
        return tabOffset() + TAB_H + (wide() ? 8 : 6);
    }

    private int tabY() {
        return top() + tabOffset();
    }

    private int listTop() {
        return top() + listOffset();
    }

    /** The rows' height is known only once they are drawn: out of sight first, so that no frame shows them, or takes a click, where they do not stay. */
    private void measure(GuiGraphics g) {
        ArfKit.scissor(g, 0, 0, 0, 0);
        contentHeight = list(g, -1, -1, 0);
        g.disableScissor();
        isMeasured = true;
    }

    /** Draws the open tab's content from {@code y} down. @return its height */
    private int list(GuiGraphics g, int mouseX, int mouseY, int y) {
        return switch (tab) {
            case "rules" -> rules(g, mouseX, mouseY, y);
            case "tips" -> tips(g, y);
            case "settings" -> settings(g, mouseX, mouseY, y);
            default -> tutorials(g, mouseX, mouseY, y);
        };
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        if (data != null && !isMeasured) {
            measure(g);
        }
        buttons.clear();
        disabledTooltip = null;
        int left = left();
        int right = left + panelW();
        BrandPaint.panel(g, left, top(), panelW(), bottom() - top(), BrandPaint.PANEL);
        boolean wide = wide();
        int logo = wide ? 30 : 22;
        int headY = top() + (wide ? 12 : 8);
        BrandPaint.logo(g, left + PAD, headY, logo);
        int titleX = left + PAD + logo + 7;
        float titleSize = wide ? 20 : 15;
        Component menuKey = TutorialKeys.MENU.getTranslatedKeyMessage();
        int capW = BrandPaint.kbdWidth(menuKey);
        Component again = Component.translatable("gui.arffornia.tutorial.menu.welcome_again");
        int againW = 6 + 10 + 4 + (int) Math.ceil(ArfKit.width(again, ArfKit.Font.DISPLAY, BrandPaint.SIZE)) + 6;
        int againX = right - PAD - capW - 6 - againW;
        int againY = headY + (logo - BUTTON_H) / 2;
        boolean againHover = mouseX >= againX && mouseX < againX + againW && mouseY >= againY && mouseY < againY + BUTTON_H;
        BrandPaint.button(g, againX, againY, againW, BUTTON_H, Component.empty(), false, againHover, true);
        BrandPaint.logo(g, againX + 6, againY + 4, 10);
        ArfKit.centredText(g, again, ArfKit.Font.DISPLAY, BrandPaint.SIZE, againX + 20, againY, BUTTON_H, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        buttons.add(new Button(againX, againY, againW, BUTTON_H, () -> minecraft.setScreen(new WelcomeScreen())));
        BrandPaint.eyebrow(g, Component.translatable("gui.arffornia.tutorial.menu.eyebrow"), titleX, headY + (logo - 12 - titleSize) / 2f - 1, BrandPaint.ACCENT,
                true);
        ArfKit.text(g, ArfKit.fit(title, ArfKit.Font.DISPLAY, titleSize, againX - 8 - titleX), ArfKit.Font.DISPLAY, titleSize, titleX,
                headY + (logo - 12 - titleSize) / 2f + 11, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        BrandPaint.kbd(g, menuKey, right - PAD - capW, headY + (logo - 13) / 2, BrandPaint.ACCENT);
        if (wide) {
            Component lead = Component.translatable("gui.arffornia.tutorial.menu.subtitle");
            Component safe = Component.translatable("gui.arffornia.tutorial.welcome.safe");
            float leadW = ArfKit.text(g, ArfKit.fit(lead, ArfKit.Font.BODY, BrandPaint.SIZE, innerW()), ArfKit.Font.BODY, BrandPaint.SIZE, left + PAD,
                    headY + logo + 8, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            if (leadW + 6 + BrandPaint.safeWidth(safe) <= innerW()) {
                BrandPaint.safe(g, safe, left + PAD + leadW + 6, headY + logo + 8);
            }
        }

        int x = left + PAD;
        int tabY = tabY();
        int tabsW = tabsWidth();
        boolean squeeze = tabsW > panelW() - 2 * PAD;
        int squeezedW = (panelW() - 2 * PAD - 3 * (TABS.size() - 1)) / TABS.size();
        for (String id : TABS) {
            Component label = Component.translatable("gui.arffornia.tutorial.menu.tab." + id);
            int w = squeeze ? squeezedW : BrandPaint.chipWidth(label);
            boolean on = id.equals(tab);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= tabY && mouseY < tabY + TAB_H;
            BrandPaint.chip(g, x, tabY, w, TAB_H, label, on, hover);
            buttons.add(new Button(x, tabY, w, TAB_H, () -> {
                tab = id;
                scroll = 0;
            }));
            x += w + 3;
        }

        int listTop = listTop();
        int listBottom = height - 8 - 12;
        int firstListButton = buttons.size();
        ArfKit.scissor(g, left, listTop, right, listBottom);
        int contentH = list(g, mouseX, mouseY, listTop - (int) scroll);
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
            if (scroll < maxScroll) {
                // A row cut at the clip reads as broken; fading it into the panel says the list goes on.
                g.fillGradient(left + 1, listBottom - 16, right - 6, listBottom, 0x001F1722, 0xF21F1722);
            }
        }
        if (disabledTooltip != null && mouseY >= listTop && mouseY < visibleBottom) {
            g.renderTooltip(font, font.split(disabledTooltip, 220), mouseX, mouseY);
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
        Component join = Component.translatable("gui.arffornia.tutorial.friend.title");
        int joinW = BrandPaint.buttonWidth(join);
        BrandPaint.tile(g, x, y + 1, 18, false, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD));
        ArfKit.centredText(g, ArfKit.fit(Component.translatable("gui.arffornia.tutorial.menu.friend_line"), ArfKit.Font.BODY, BrandPaint.SIZE,
                w - joinW - 8 - 24), ArfKit.Font.BODY, BrandPaint.SIZE, x + 24, y, 20, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        button(g, mouseX, mouseY, x + w, y + 1, join, ArfKit.Variant.GHOST, () -> minecraft.setScreen(new FriendScreen()));
        return y + 20 - y0;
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
        int buttonsW = labels.stream().mapToInt(BrandPaint::buttonWidth).sum() + 4 * (labels.size() - 1);
        int textX = x + 8 + 24 + 7;
        int textW = x + w - PAD - buttonsW - 8 - textX;
        String status = current ? "playing" : row.status();
        int statusColour = done && !current ? BrandPaint.TEXT : "paused".equals(status) || current ? BrandPaint.ACCENT : BrandPaint.MUTED;
        Component meta = Component.translatable(row.world() ? "gui.arffornia.tutorial.menu.meta_world" : "gui.arffornia.tutorial.menu.meta",
                minutes(row.minutes()), Component.translatable("gui.arffornia.tutorial.status." + status)
                        .withStyle(st -> st.withColor(statusColour & 0xFFFFFF)));
        List<FormattedText> metaLines = ArfKit.wrap(meta, ArfKit.Font.BODY, BrandPaint.SIZE, textW, 2);
        boolean hasSteps = row.steps() > 0 && (started || done) && !done;
        boolean lit = current || "paused".equals(row.status()) || "in_progress".equals(row.status());
        int titleTop = wide() ? 7 : 5;
        int metaTop = titleTop + (wide() ? 13 : 12);
        int head = Math.max(wide() ? ROW_H : 30, metaTop + metaLines.size() * 11 + (hasSteps ? 10 : 0) + (wide() ? 7 : 5));
        int h = current ? head + BUTTON_H + 6 : head;

        BrandPaint.row(g, x, y, w, h, lit, false);
        BrandPaint.tile(g, x + 8, y + (head - 24) / 2f, 24, lit, row.icon());
        if (row.icon().isEmpty()) {
            ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.BODY, x + 20, y + (head - 24) / 2f, 24,
                    BrandPaint.TEXT, TutorialPaint.Align.CENTER);
        }
        int bx = x + w - 8;
        int by = y + (head - BUTTON_H) / 2;
        if (current) {
            bx = button(g, mouseX, mouseY, bx, by, labels.get(0), ArfKit.Variant.SECONDARY, () -> act(Request.LEAVE, ""));
            button(g, mouseX, mouseY, bx - 4, by, labels.get(1), ArfKit.Variant.PRIMARY, () -> act(Request.SKIP_STEP, ""));
            int rx = x + w - 8;
            int bottomY = y + head - 2;
            boolean leads = data.leader().isEmpty();
            Component leaderOnly = leads ? null : Component.translatable("gui.arffornia.tutorial.notice.rewind_leader_only", data.leader());
            rx = button(g, mouseX, mouseY, rx, bottomY, rewind.get(0), ArfKit.Variant.GHOST, leads, leaderOnly,
                    () -> RestartConfirm.open(this, row.title(), data.inPlot()));
            rx = button(g, mouseX, mouseY, rx - 4, bottomY, rewind.get(1), ArfKit.Variant.SECONDARY, leads && row.step() > 1, leaderOnly,
                    () -> act(Request.PREVIOUS_STEP, ""));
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
        int tagW = showNew ? BrandPaint.badgeWidth(tag) + 4 : 0;
        float titleSize = wide() ? 11 : 10;
        float titleW = ArfKit.text(g, ArfKit.fit(row.title(), ArfKit.Font.DISPLAY, titleSize, textW - tagW), ArfKit.Font.DISPLAY, titleSize, textX, y + titleTop,
                BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        if (showNew) {
            BrandPaint.badge(g, tag, (int) Math.ceil(textX + titleW + 4), y + titleTop - 1, BrandPaint.GOLD, BrandPaint.ORANGE);
        }
        float ty = y + metaTop + ArfKit.lines(g, metaLines, BrandPaint.SIZE, 11, textX, y + metaTop, BrandPaint.MUTED);
        if (hasSteps) {
            Component steps = Component.translatable("gui.arffornia.tutorial.menu.steps", row.step(), row.steps());
            float stepsW = ArfKit.width(steps, ArfKit.Font.DISPLAY, BrandPaint.SIZE);
            int barW = (int) Math.min(wide() ? 140 : 70, textW - stepsW - 6);
            float k = Math.max(0, row.step() - 1) / (float) row.steps();
            if (barW >= 24) {
                BrandPaint.bar(g, textX, ty + 4, barW, 3, k);
                ArfKit.text(g, steps, ArfKit.Font.DISPLAY, BrandPaint.SIZE, textX + barW + 5, ty + 1, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            } else {
                ArfKit.text(g, steps, ArfKit.Font.DISPLAY, BrandPaint.SIZE, textX, ty + 1, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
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
        return button(g, mouseX, mouseY, right, y, label, variant, active, null, action);
    }

    /** {@code whyDisabled}, when given, is shown as a tooltip over the button while it is greyed out. */
    private int button(GuiGraphics g, int mouseX, int mouseY, int right, int y, Component label, ArfKit.Variant variant, boolean active,
                       @Nullable Component whyDisabled, Runnable action) {
        int w = BrandPaint.buttonWidth(label);
        int x = right - w;
        int h = BUTTON_H;
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        BrandPaint.button(g, x, y, w, h, label, variant == ArfKit.Variant.PRIMARY, active && over, active);
        if (active) {
            buttons.add(new Button(x, y, w, h, action));
        } else if (over && whyDisabled != null) {
            disabledTooltip = whyDisabled;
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
            BrandPaint.row(g, x, y, w, h, false, false);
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
                BrandPaint.badge(g, watch, x + 4, y + 4, BrandPaint.GOLD, BrandPaint.ORANGE);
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
        ArfKit.centredText(g, ArfKit.fit(Component.translatable("gui.arffornia.tutorial.rules.guide"), ArfKit.Font.BODY, BrandPaint.SIZE,
                ctaX - 8 - left() - PAD), ArfKit.Font.BODY, BrandPaint.SIZE, left() + PAD, y, BUTTON_H, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        return y + BUTTON_H - y0;
    }

    // ------------------------------------------------------------------ tips log

    private int tips(GuiGraphics g, int y0) {
        if (data == null) {
            loading(g, y0);
            return 0;
        }
        if (data.tips().isEmpty()) {
            List<FormattedText> lines = ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.tips.empty"), ArfKit.Font.BODY, ArfKit.BODY, innerW() - 40, 3);
            BrandPaint.tile(g, width / 2f - 17, y0 + 13, 34, false, net.minecraft.world.item.ItemStack.EMPTY);
            ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.TITLE, width / 2f, y0 + 13, 34,
                    BrandPaint.MUTED, TutorialPaint.Align.CENTER);
            TutorialPaint.lines(g, lines, ArfKit.BODY, 12, width / 2f, y0 + 56, ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
            return 90;
        }
        int x = left() + PAD;
        int w = innerW();
        int y = y0;
        for (Tip tip : data.tips()) {
            Component category = Component.translatable("gui.arffornia.tutorial.category." + tip.category());
            int cw = BrandPaint.badgeWidth(category);
            int textW = w - 39 - cw - 16;
            List<FormattedText> text = ArfKit.wrap(KeyText.expand(tip.text()), ArfKit.Font.UI, ArfKit.BODY, textW, 2);
            List<FormattedText> hint = tip.hint().getString().isEmpty() ? List.of()
                    : ArfKit.wrap(KeyText.expand(tip.hint()), ArfKit.Font.BODY, BrandPaint.SIZE, textW, 2);
            int h = Math.max(TIP_H, 7 + text.size() * 12 + hint.size() * 11 + 7);
            BrandPaint.row(g, x, y, w, h, false, false);
            BrandPaint.tile(g, x + 8, y + (h - 24) / 2f, 24, false, tip.icon());
            if (tip.icon().isEmpty()) {
                ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.tip_mark"), ArfKit.Font.STRONG, ArfKit.BODY, x + 20, y + (h - 24) / 2f, 24,
                        BrandPaint.TEXT, TutorialPaint.Align.CENTER);
            }
            float ty = y + 7;
            ty += ArfKit.lines(g, text, ArfKit.BODY, 12, x + 39, ty, BrandPaint.TEXT);
            ArfKit.lines(g, hint, BrandPaint.SIZE, 11, x + 39, ty, BrandPaint.MUTED);
            BrandPaint.badge(g, category, x + w - 8 - cw, y + 7, ArfTokens.PLUM_300, ArfTokens.PLUM_300);
            y += h + 4;
        }
        return y - y0;
    }

    // ------------------------------------------------------------------ settings

    private int settings(GuiGraphics g, int mouseX, int mouseY, int y0) {
        int x = left() + PAD;
        int w = innerW();
        int y = y0 + 4;
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.settings.categories"), ArfKit.Font.UI, BrandPaint.SIZE, x, y, BrandPaint.ACCENT,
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
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.settings.tracker"), ArfKit.Font.UI, BrandPaint.SIZE, x, y, BrandPaint.ACCENT,
                TutorialPaint.Align.LEFT);
        y += 12;
        boolean compact = ClientConfig.TUTORIAL_COMPACT.get();
        y = toggle(g, mouseX, mouseY, x, y, w, Component.translatable("gui.arffornia.tutorial.settings.compact"),
                Component.translatable("gui.arffornia.tutorial.settings.compact.line", KeyText.cap(TutorialKeys.HINT.getTranslatedKeyMessage())), compact,
                () -> ClientConfig.TUTORIAL_COMPACT.set(!compact));
        y += 6;
        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.settings.keys"), ArfKit.Font.UI, BrandPaint.SIZE, x, y, BrandPaint.ACCENT,
                TutorialPaint.Align.LEFT);
        y += 14;
        y = keyLine(g, x, y, TutorialKeys.HELP.getTranslatedKeyMessage(), Component.translatable("key.arffornia.help"));
        y = keyLine(g, x, y, TutorialKeys.MENU.getTranslatedKeyMessage(), Component.translatable("key.arffornia.tutorial_menu"));
        y = keyLine(g, x, y, TutorialKeys.HINT.getTranslatedKeyMessage(), Component.translatable("gui.arffornia.tutorial.settings.hint_key"));
        ArfKit.text(g, ArfKit.fit(Component.translatable("gui.arffornia.tutorial.settings.rebind"), ArfKit.Font.BODY, BrandPaint.SIZE, w), ArfKit.Font.BODY,
                BrandPaint.SIZE, x, y + 2, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        return y + 14 - y0;
    }

    private int keyLine(GuiGraphics g, int x, int y, Component key, Component label) {
        int cap = BrandPaint.kbd(g, key, x, y, BrandPaint.ACCENT);
        ArfKit.centredText(g, label, ArfKit.Font.BODY, BrandPaint.SIZE, x + cap + 8, y, 13, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        return y + 16;
    }

    private int toggle(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, Component label, Component line, boolean on, Runnable action) {
        int h = 32;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        BrandPaint.row(g, x, y, w, h, false, hover);
        ArfKit.text(g, ArfKit.fit(label, ArfKit.Font.DISPLAY, ArfKit.BODY, w - 56), ArfKit.Font.DISPLAY, ArfKit.BODY, x + 8, y + 5, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        ArfKit.lines(g, ArfKit.wrap(line, ArfKit.Font.BODY, BrandPaint.SIZE, w - 56, 1), BrandPaint.SIZE, 11, x + 8, y + 18, BrandPaint.MUTED);
        float sx = x + w - 36;
        float sy = y + h / 2f - 6;
        TitlePainter.roundedBar(g, sx, sy, 24, 12, on ? BrandPaint.ORANGE : ArfKit.CONTROL_BORDER);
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
