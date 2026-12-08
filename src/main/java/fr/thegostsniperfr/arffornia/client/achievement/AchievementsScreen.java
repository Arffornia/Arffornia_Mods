package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementsScreenPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementsScreenPacket.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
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
public class AchievementsScreen extends Screen {
    private static final int MAX_WIDTH = 480;
    private static final int CARD_H = 52;
    private static final int GAP = 4;
    private static final int TAB_H = 14;
    private static final int TAB_GAP = 3;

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

    private int listTop() {
        return top() + 36 + tabRows() * (TAB_H + 3) + 4;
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
            labels += font.width(tabLabel(i));
        }
        int pad = labels + count * 12 + (count - 1) * TAB_GAP <= available ? 12 : 8;
        List<List<Integer>> rows = new ArrayList<>();
        List<Integer> row = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < count; i++) {
            int w = font.width(tabLabel(i)) + pad;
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
        int y = top() + 36;
        for (List<Integer> r : rows) {
            int natural = 0;
            for (int i : r) {
                natural += font.width(tabLabel(i)) + pad;
            }
            int spare = rows.size() > 1 ? available - natural - (r.size() - 1) * TAB_GAP : 0;
            int x = left;
            for (int k = 0; k < r.size(); k++) {
                int extra = spare / r.size() + (k < spare % r.size() ? 1 : 0);
                int w = font.width(tabLabel(r.get(k))) + pad + extra;
                boxes.add(new int[] {x, y, w});
                x += w + TAB_GAP;
            }
            y += TAB_H + 3;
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
                used += font.width(tabLabel(next)) + pad + (k == 0 ? 0 : TAB_GAP);
                row.add(next);
            }
            if (used > available) {
                return java.util.Optional.empty();
            }
            rows.add(row);
        }
        return java.util.Optional.of(rows);
    }

    private int tabRows() {
        List<int[]> boxes = tabBoxes();
        return boxes.isEmpty() ? 1 : (boxes.getLast()[1] - (top() + 36)) / (TAB_H + 3) + 1;
    }

    private Component tabLabel(int index) {
        return index == 0 ? Component.translatable("gui.arffornia.achievements.all")
                : Component.translatable("gui.arffornia.achievements.category." + categories.get(index - 1));
    }

    private int contentHeight() {
        int rows = (visible().size() + columns() - 1) / columns();
        return Math.max(0, rows * (CARD_H + GAP) - GAP);
    }

    private int maxScroll() {
        return Math.max(0, contentHeight() - (bottom() - 8 - listTop()));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (GuiLint.on()) {
            tabBoxes().forEach(b -> GuiLint.target("tab", b[0], b[1], b[2], TAB_H, ""));
        }
        int left = left();
        int right = left + panelWidth();
        graphics.fill(left - 1, top() - 1, right + 1, bottom() + 1, 0xFF3A2C3E);
        graphics.fillGradient(left, top(), right, bottom(), 0xF0201722, 0xF0150F17);
        graphics.fill(left, top(), right, top() + 2, 0xFFFF7300);

        graphics.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), left + 8, top() + 9, 0xFFFFFF, false);
        Component summary = Component.translatable("gui.arffornia.achievements.summary", data.earnedLevels())
                .append(data.secretsLeft() > 0 ? Component.translatable("gui.arffornia.achievements.secrets", data.secretsLeft()) : Component.empty());
        graphics.drawString(font, summary.copy().withStyle(ChatFormatting.GRAY), left + 8, top() + 21, 0xFFFFFF, false);
        Component score = Component.translatable("gui.arffornia.achievements.score", data.score()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        graphics.drawString(font, score, right - 8 - font.width(score), top() + 9, 0xFFFFFF, false);
        Component scoreHint = Component.translatable("gui.arffornia.achievements.score_hint");
        graphics.drawString(font, scoreHint.copy().withStyle(ChatFormatting.DARK_GRAY), right - 8 - font.width(scoreHint), top() + 21, 0xFFFFFF, false);

        List<int[]> boxes = tabBoxes();
        for (int i = 0; i < boxes.size(); i++) {
            int[] b = boxes.get(i);
            boolean on = i == 0 ? category.isEmpty() : categories.get(i - 1).equals(category);
            boolean hover = mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + TAB_H;
            graphics.fill(b[0], b[1], b[0] + b[2], b[1] + TAB_H, on ? 0xFFFF8C2E : hover ? 0xFF3A2C3E : 0xFF2A1F2D);
            graphics.drawString(font, tabLabel(i), b[0] + (b[2] - font.width(tabLabel(i))) / 2, b[1] + 3, on ? 0xFF1A0900 : 0xFFD8CCD6, false);
        }

        int listTop = listTop();
        int listBottom = bottom() - 8;
        List<Entry> entries = visible();
        Entry hovered = null;
        graphics.enableScissor(left, listTop, right, listBottom);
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
            graphics.drawCenteredString(font, Component.translatable("gui.arffornia.achievements.empty").withStyle(ChatFormatting.GRAY), width / 2, listTop + 20, 0xFFFFFF);
        }
        if (maxScroll() > 0) {
            int track = listBottom - listTop;
            int thumb = Math.max(16, track * track / (track + maxScroll()));
            int thumbY = listTop + (int) ((track - thumb) * (scroll / maxScroll()));
            graphics.fill(right - 4, thumbY, right - 2, thumbY + thumb, 0xFF6D6370);
        }
        if (hovered != null) {
            graphics.renderComponentTooltip(font, tooltip(hovered), mouseX, mouseY);
        }
    }

    private void renderCard(GuiGraphics graphics, Entry entry, int x, int y, int w) {
        Tier tier = Tier.of(entry.tier());
        boolean earned = entry.earned();
        graphics.fill(x, y, x + w, y + CARD_H, earned ? 0xFF2E2233 : 0xFF231A26);
        if (earned) {
            graphics.fill(x, y, x + 2, y + CARD_H, 0xFF000000 | tier.colour());
        }
        AchievementBadge.draw(graphics, entry.icon(), tier, x + 6, y + 9, 32, !earned);
        if (entry.masked()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            graphics.drawCenteredString(font, Component.translatable("gui.arffornia.achievements.question"), x + 22, y + 21, 0xFFB9ADB6);
            graphics.pose().popPose();
        }
        int textX = x + 44;
        int textW = w - 50;
        graphics.drawString(font, ellipsize(entry.name(), textW), textX, y + 5, earned ? 0xFFFFFFFF : 0xFFB9ADB6, false);
        List<FormattedCharSequence> lines = font.split(entry.description(), textW);
        for (int l = 0; l < Math.min(2, lines.size()); l++) {
            graphics.drawString(font, lines.get(l), textX, y + 16 + l * 9, earned ? 0xFFB9ADB6 : 0xFF8F7D8A, false);
        }
        int footY = y + CARD_H - 11;
        if (entry.target() > 0) {
            Component counter = Component.translatable("gui.arffornia.achievements.progress", entry.progress(), entry.target());
            int barW = Math.max(20, Math.min(textW - font.width(counter) - 6, 120));
            graphics.fill(textX, footY + 2, textX + barW, footY + 6, 0xFF3A2C3E);
            graphics.fill(textX, footY + 2, textX + (int) (barW * Mth.clamp(entry.progress() / (double) entry.target(), 0, 1)), footY + 6, 0xFFFF8C2E);
            graphics.drawString(font, counter, textX + barW + 4, footY, 0xFFD8CCD6, false);
        } else {
            Component tierText = Component.translatable("achievement.arffornia.tier." + tier.id()).withStyle(ChatFormatting.BOLD);
            graphics.drawString(font, tierText, textX, footY, 0xFF000000 | tier.colour(), false);
            String date = earned ? date(entry.unlockedAt()) : "";
            Component meta = earned
                    ? Component.translatable("gui.arffornia.achievements.points_date", entry.points(), date)
                    : Component.translatable("gui.arffornia.achievements.points", entry.points());
            graphics.drawString(font, meta, textX + font.width(tierText) + 6, footY, 0xFF8F7D8A, false);
        }
    }

    private FormattedCharSequence ellipsize(Component text, int width) {
        if (font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        return font.split(text, width - font.width("…")).getFirst();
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        List<int[]> boxes = tabBoxes();
        for (int i = 0; i < boxes.size(); i++) {
            int[] b = boxes.get(i);
            if (mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + TAB_H) {
                category = i == 0 ? "" : categories.get(i - 1);
                scroll = 0;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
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
