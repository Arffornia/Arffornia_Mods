package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementsScreenPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementsScreenPacket.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Our own Achievements screen (spec 024 D10), not the vanilla advancements one: the score in the header, tabs by
 * category, one card per achievement with its badge, name, description, progress bar, unlock date and rarity.
 * Locked badges are grey; hidden ones show their hint until earned.
 */
public class AchievementsScreen extends FitScreen {
    private static final int MAX_WIDTH = 480;
    private static final int CARD_H = 52;
    private static final int GAP = 4;
    private static final int TAB_H = ArfKit.TAB_H;
    private static final int HEADER_TOP = 6;
    private static final int HEADER_H = 32;
    private static final int TAB_GAP = 4;

    private final ClientboundAchievementsScreenPacket data;
    private final List<String> categories;
    private String category = "";
    private double scroll;

    public AchievementsScreen(ClientboundAchievementsScreenPacket data) {
        super(Component.translatable("gui.arffornia.achievements.title"));
        this.data = data;
        Set<String> present = new LinkedHashSet<>();
        for (String known : List.of("tutorial", "progression", "factory", "adventure", "team", "community", "fun", "event")) {
            if (data.entries().stream().anyMatch(e -> e.category().equals(known))) {
                present.add(known);
            }
        }
        data.entries().forEach(e -> present.add(e.category()));
        this.categories = List.copyOf(present);
    }

    public static void open(ClientboundAchievementsScreenPacket data) {
        Minecraft.getInstance().setScreen(new AchievementsScreen(data));
    }

    @Override
    protected void init() {
        fitInit();
    }

    @Override
    protected int naturalWidth() {
        return 424;
    }

    @Override
    protected int naturalHeight() {
        return 240;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), panelWidth(), bottom() - top());
    }

    private int panelWidth() {
        return Math.min(width - 16, MAX_WIDTH);
    }

    private int left() {
        return (width - panelWidth()) / 2;
    }

    private int top() {
        return 8;
    }

    private int bottom() {
        return height - 8;
    }

    private int tabsTop() {
        return top() + HEADER_TOP + HEADER_H + 2;
    }

    private int listTop() {
        return tabsTop() + tabRows() * (TAB_H + 4) + 4;
    }

    private int columns() {
        return panelWidth() >= 380 ? 2 : 1;
    }

    private List<Entry> visible() {
        return data.entries().stream().filter(e -> category.isEmpty() || e.category().equals(category)).toList();
    }

    /**
     * Tab boxes {x, y, width}: one row when the labels fit with tighter padding, else rows stretched to the panel
     * width so a wrapped bar still reads as one block (French labels are longer). Wrapped rows share the tabs evenly.
     */
    private List<int[]> tabBoxes() {
        int left = left() + 8;
        int available = panelWidth() - 16;
        int count = categories.size() + 1;
        int labels = 0;
        for (int i = 0; i < count; i++) {
            labels += tabW(i);
        }
        int pad = labels + count * 24 + (count - 1) * TAB_GAP <= available ? 24 : 12;
        List<List<Integer>> rows = new ArrayList<>();
        List<Integer> row = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < count; i++) {
            int w = tabW(i) + pad;
            if (!row.isEmpty() && used + TAB_GAP + w > available) {
                rows.add(row);
                row = new ArrayList<>();
                used = 0;
            }
            used += (row.isEmpty() ? 0 : TAB_GAP) + w;
            row.add(i);
        }
        rows.add(row);
        if (rows.size() > 1) {
            rows = balanced(rows.size(), count, pad, available).orElse(rows);
        }
        List<int[]> boxes = new ArrayList<>();
        int y = tabsTop();
        for (List<Integer> r : rows) {
            int natural = 0;
            for (int i : r) {
                natural += tabW(i) + pad;
            }
            int spare = rows.size() > 1 ? available - natural - (r.size() - 1) * TAB_GAP : 0;
            int x = left;
            for (int k = 0; k < r.size(); k++) {
                int extra = spare / r.size() + (k < spare % r.size() ? 1 : 0);
                int w = tabW(r.get(k)) + pad + extra;
                boxes.add(new int[] {x, y, w});
                x += w + TAB_GAP;
            }
            y += TAB_H + 4;
        }
        return boxes;
    }

    /** The tabs split into {@code rowCount} rows of near-equal counts, if every row fits. */
    private java.util.Optional<List<List<Integer>>> balanced(int rowCount, int count, int pad, int available) {
        List<List<Integer>> rows = new ArrayList<>();
        int next = 0;
        for (int r = 0; r < rowCount; r++) {
            int size = count / rowCount + (r < count % rowCount ? 1 : 0);
            List<Integer> row = new ArrayList<>();
            int used = 0;
            for (int k = 0; k < size; k++, next++) {
                used += tabW(next) + pad + (k == 0 ? 0 : TAB_GAP);
                row.add(next);
            }
            if (used > available) {
                return java.util.Optional.empty();
            }
            rows.add(row);
        }
        return java.util.Optional.of(rows);
    }

    private int tabW(int index) {
        return (int) Math.ceil(ArfKit.width(tabLabel(index), ArfKit.Font.UI, ArfKit.BODY));
    }

    private int tabRows() {
        List<int[]> boxes = tabBoxes();
        return boxes.isEmpty() ? 1 : (boxes.getLast()[1] - tabsTop()) / (TAB_H + 4) + 1;
    }

    private Component tabLabel(int index) {
        return index == 0 ? Component.translatable("gui.arffornia.achievements.all")
                : Component.translatable("gui.arffornia.achievements.category." + categories.get(index - 1));
    }

    @Override
    protected int contentHeight() {
        return listTop() + listHeight() + 8 + 8;
    }

    private int listHeight() {
        int rows = (visible().size() + columns() - 1) / columns();
        return Math.max(0, rows * (CARD_H + GAP) - GAP);
    }

    private int maxScroll() {
        return Math.max(0, listHeight() - (bottom() - 8 - listTop()));
    }

    @Override
    protected void fitRender(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.fitRender(graphics, mouseX, mouseY, partialTick);
        if (GuiLint.on()) {
            tabBoxes().forEach(b -> GuiLint.target(graphics, "tab", b[0], b[1], b[2], TAB_H, ""));
        }
        int left = left();
        int right = left + panelWidth();
        ArfKit.panel(graphics, left, top(), panelWidth(), bottom() - top());

        Component score = Component.translatable("gui.arffornia.achievements.score", data.score());
        Component scoreHint = Component.translatable("gui.arffornia.achievements.score_hint");
        float scoreW = Math.max(ArfKit.width(score, ArfKit.Font.DISPLAY, ArfKit.TITLE), ArfKit.width(scoreHint, ArfKit.Font.BODY, ArfKit.CAPTION));
        Component summary = Component.translatable("gui.arffornia.achievements.summary", data.earnedLevels())
                .append(data.secretsLeft() > 0 ? Component.translatable("gui.arffornia.achievements.secrets", data.secretsLeft()) : Component.empty());
        ArfKit.header(graphics, left + 8, top() + HEADER_TOP, (int) (panelWidth() - 24 - scoreW), title, summary);
        ArfKit.text(graphics, score, ArfKit.Font.DISPLAY, ArfKit.TITLE, right - 8, top() + 8, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.RIGHT);
        ArfKit.text(graphics, scoreHint, ArfKit.Font.BODY, ArfKit.CAPTION, right - 8, top() + 22, ArfTokens.TEXT_MUTED, TutorialPaint.Align.RIGHT);

        List<int[]> boxes = tabBoxes();
        ArfKit.tabRule(graphics, left + 8, boxes.getLast()[1], panelWidth() - 16);
        for (int i = 0; i < boxes.size(); i++) {
            int[] b = boxes.get(i);
            boolean on = i == 0 ? category.isEmpty() : categories.get(i - 1).equals(category);
            boolean hover = mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + TAB_H;
            ArfKit.tab(graphics, b[0], b[1], b[2], tabLabel(i), on, hover);
        }

        int listTop = listTop();
        int listBottom = bottom() - 8;
        List<Entry> entries = visible();
        Entry hovered = null;
        ArfKit.scissor(graphics, left, listTop, right, listBottom);
        int columns = columns();
        int cardW = (panelWidth() - 16 - (columns - 1) * GAP) / columns;
        for (int i = 0; i < entries.size(); i++) {
            int x = left + 8 + (i % columns) * (cardW + GAP);
            int y = listTop + (i / columns) * (CARD_H + GAP) - (int) scroll;
            if (y + CARD_H < listTop || y > listBottom) {
                continue;
            }
            Entry entry = entries.get(i);
            renderCard(graphics, entry, x, y, cardW);
            if (mouseX >= x && mouseX < x + cardW && mouseY >= Math.max(y, listTop) && mouseY < Math.min(y + CARD_H, listBottom)) {
                hovered = entry;
            }
        }
        graphics.disableScissor();
        if (entries.isEmpty()) {
            ArfKit.text(graphics, Component.translatable("gui.arffornia.achievements.empty"), ArfKit.Font.BODY, ArfKit.BODY, width / 2f, listTop + 20,
                    ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
        }
        GuiLint.viewport(graphics, left, listTop, right - left, listBottom - listTop, listHeight());
        if (maxScroll() > 0) {
            int track = listBottom - listTop;
            int thumb = Math.max(16, track * track / (track + maxScroll()));
            int thumbY = listTop + (int) ((track - thumb) * (scroll / maxScroll()));
            graphics.fill(right - 4, thumbY, right - 2, thumbY + thumb, ArfKit.CONTROL_BORDER);
        }
        if (hovered != null) {
            graphics.renderComponentTooltip(font, tooltip(hovered), mouseX, mouseY);
        }
    }

    private void renderCard(GuiGraphics graphics, Entry entry, int x, int y, int w) {
        Tier tier = Tier.of(entry.tier());
        boolean earned = entry.earned();
        ArfKit.card(graphics, x, y, w, CARD_H, false, earned ? 0xFF000000 | tier.colour() : 0);
        AchievementBadge.draw(graphics, entry.icon(), tier, x + 6, y + 10, 32, !earned);
        if (entry.masked()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            ArfKit.text(graphics, Component.translatable("gui.arffornia.achievements.question"), ArfKit.Font.DISPLAY, ArfKit.TITLE, x + 22, y + 20,
                    ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
            graphics.pose().popPose();
        }
        int textX = x + 44;
        int textW = w - 52;
        ArfKit.text(graphics, ArfKit.fit(entry.name(), ArfKit.Font.UI, ArfKit.BODY, textW), ArfKit.Font.UI, ArfKit.BODY, textX, y + 4,
                earned ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        ArfKit.lines(graphics, ArfKit.wrap(entry.description(), ArfKit.Font.BODY, ArfKit.CAPTION, textW, 2), ArfKit.CAPTION, 10, textX, y + 16,
                ArfTokens.TEXT_MUTED);
        int footY = y + CARD_H - 13;
        if (entry.target() > 0) {
            Component counter = Component.translatable("gui.arffornia.achievements.progress", entry.progress(), entry.target());
            float counterW = ArfKit.width(counter, ArfKit.Font.LABEL, ArfKit.CAPTION);
            int barW = (int) Math.max(20, Math.min(textW - counterW - 6, 120));
            ArfKit.progress(graphics, textX, footY + 2, barW, 6, (float) Mth.clamp(entry.progress() / (double) entry.target(), 0, 1));
            ArfKit.text(graphics, counter, ArfKit.Font.LABEL, ArfKit.CAPTION, textX + barW + 4, footY, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        } else {
            Component tierText = Component.translatable("achievement.arffornia.tier." + tier.id());
            float tierW = ArfKit.text(graphics, tierText, ArfKit.Font.LABEL, ArfKit.CAPTION, textX, footY, earned ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED,
                    TutorialPaint.Align.LEFT);
            graphics.fill(textX, footY + 10, textX + (int) tierW, footY + 11, 0xFF000000 | tier.colour());
            String date = earned ? date(entry.unlockedAt()) : "";
            Component meta = earned
                    ? Component.translatable("gui.arffornia.achievements.points_date", entry.points(), date)
                    : Component.translatable("gui.arffornia.achievements.points", entry.points());
            ArfKit.text(graphics, ArfKit.fit(meta, ArfKit.Font.BODY, ArfKit.CAPTION, textW - tierW - 6), ArfKit.Font.BODY, ArfKit.CAPTION,
                    textX + tierW + 6, footY, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        }
    }

    private List<Component> tooltip(Entry entry) {
        List<Component> lines = new ArrayList<>();
        lines.add(entry.name().copy().withStyle(ChatFormatting.BOLD));
        lines.add(entry.description().copy().withStyle(ChatFormatting.GRAY));
        Tier tier = Tier.of(entry.tier());
        lines.add(Component.translatable("toast.arffornia.achievement.tier", Component.translatable("achievement.arffornia.tier." + tier.id()), entry.points())
                .withStyle(style -> style.withColor(tier.colour())));
        if (entry.share() >= 0) {
            lines.add(Component.translatable("gui.arffornia.achievements.rarity", String.format(Locale.ROOT, entry.share() < 0.1f ? "%.1f" : "%.0f", entry.share() * 100))
                    .withStyle(ChatFormatting.DARK_AQUA));
        } else {
            lines.add(Component.translatable("gui.arffornia.achievements.rarity_later").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (entry.earned()) {
            lines.add(Component.translatable("gui.arffornia.achievements.earned_on", date(entry.unlockedAt())).withStyle(ChatFormatting.DARK_GREEN));
        }
        if (entry.retired()) {
            lines.add(Component.translatable("gui.arffornia.achievements.retired").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        return lines;
    }

    private String date(long epochMillis) {
        if (epochMillis <= 0) {
            return "";
        }
        String code = Minecraft.getInstance().options.languageCode.replace('_', '-');
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.forLanguageTag(code))
                .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        List<int[]> boxes = tabBoxes();
        for (int i = 0; i < boxes.size(); i++) {
            int[] b = boxes.get(i);
            if (mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + TAB_H) {
                category = i == 0 ? "" : categories.get(i - 1);
                scroll = 0;
                return true;
            }
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean fitScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - scrollY * (CARD_H + GAP) / 2.0, 0, maxScroll());
        return true;
    }

    /** For the screenshot harness: the given category, or every one with {@code ""}. */
    public void showCategory(String id) {
        category = id;
        scroll = 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
