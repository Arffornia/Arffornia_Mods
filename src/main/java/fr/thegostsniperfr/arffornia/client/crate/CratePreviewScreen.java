package fr.thegostsniperfr.arffornia.client.crate;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundCratePreviewPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** A crate's contents with exact odds and, for the streak crate, the week strip (spec 020, D4 and "Streak calendar"). */
public class CratePreviewScreen extends FitScreen {
    private static final int WIDTH = 304;
    private static final int COLUMNS = 5;
    private static final int CELL_W = 56;
    private static final int CELL_H = 40;
    private static final int DAY_W = 36;
    private static final int DAY_GAP = 4;
    private static final int DAY_H = 44;

    private final ClientboundCratePreviewPacket preview;

    public CratePreviewScreen(ClientboundCratePreviewPacket preview) {
        super(preview.name());
        this.preview = preview;
    }

    public static void open(ClientboundCratePreviewPacket preview) {
        Minecraft.getInstance().setScreen(new CratePreviewScreen(preview));
    }

    /** Up to two decimals, no trailing zeros: 40, 12.5, 0.03. */
    static String percent(float chance) {
        return new BigDecimal(chance * 100.0).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    @Override
    protected void init() {
        fitInit();
    }

    @Override
    protected int naturalWidth() {
        return WIDTH + 8;
    }

    @Override
    protected int naturalHeight() {
        return panelHeight() + 8;
    }

    private int calendarHeight() {
        if (!preview.hasCalendar()) {
            return 0;
        }
        return preview.calendar().isPresent() ? DAY_H + 24 : 20;
    }

    private int panelHeight() {
        int rows = (preview.entries().size() + COLUMNS - 1) / COLUMNS;
        return 32 + calendarHeight() + 16 + Math.max(1, rows) * CELL_H + 28;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area((width - WIDTH) / 2f, Math.max(4, (height - panelHeight()) / 2), WIDTH, panelHeight());
    }

    @Override
    protected void fitRender(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = (width - WIDTH) / 2;
        int top = Math.max(4, (height - panelHeight()) / 2);
        ArfKit.panel(graphics, left, top, WIDTH, panelHeight());
        int x = left + ArfKit.PAD;
        int inner = WIDTH - 2 * ArfKit.PAD;
        ArfKit.text(graphics, ArfKit.fit(title, ArfKit.Font.DISPLAY, ArfKit.DISPLAY, inner - 80), ArfKit.Font.DISPLAY, ArfKit.DISPLAY, x, top + 8,
                ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        Component rarity = Component.translatable("gui.arffornia.crate.rarity." + preview.rarity().getSerializedName());
        ArfKit.badge(graphics, rarity, left + WIDTH - ArfKit.PAD - ArfKit.snap(ArfKit.width(rarity, ArfKit.Font.LABEL, ArfKit.CAPTION) + 12), top + 10,
                0xFF000000 | preview.rarity().colour());

        int y = top + 32;
        List<Component> tooltip = null;
        if (preview.hasCalendar()) {
            if (preview.calendar().isPresent()) {
                tooltip = renderCalendar(graphics, preview.calendar().get(), left, y, mouseX, mouseY);
            } else {
                ArfKit.text(graphics, Component.translatable("gui.arffornia.crate.calendar_unavailable"), ArfKit.Font.BODY, ArfKit.CAPTION, x, y,
                        ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
            }
            y += calendarHeight();
        }

        ArfKit.label(graphics, Component.translatable("gui.arffornia.crate.contents"), x, y, inner);
        y += 16;
        if (preview.entries().isEmpty()) {
            ArfKit.text(graphics, Component.translatable("gui.arffornia.crate.empty"), ArfKit.Font.BODY, ArfKit.BODY, width / 2f, y + 12,
                    ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
        }
        int gridLeft = left + (WIDTH - COLUMNS * CELL_W + 4) / 2;
        for (int i = 0; i < preview.entries().size(); i++) {
            ClientboundCratePreviewPacket.Entry entry = preview.entries().get(i);
            int cellX = gridLeft + (i % COLUMNS) * CELL_W;
            int cellY = y + (i / COLUMNS) * CELL_H;
            int w = CELL_W - 4;
            int h = CELL_H - 4;
            boolean hovered = mouseX >= cellX && mouseX < cellX + w && mouseY >= cellY && mouseY < cellY + h;
            ArfKit.card(graphics, cellX, cellY, w, h, hovered, 0xFF000000 | entry.rarity().colour());
            String amount = entry.minCount() == entry.maxCount() ? (entry.minCount() > 1 ? Integer.toString(entry.minCount()) : null)
                    : entry.minCount() + "-" + entry.maxCount();
            // Beside the icon: "16-32" over it hides the item.
            Component count = amount == null ? Component.empty() : Component.translatable("gui.arffornia.crate.count", amount);
            float countW = amount == null ? 0 : ArfKit.width(count, ArfKit.Font.LABEL, ArfKit.CAPTION) + 2;
            int itemX = Math.round(cellX + (w - 16 - countW) / 2f);
            graphics.renderItem(entry.stack(), itemX, cellY + 3);
            if (amount != null) {
                ArfKit.centredText(graphics, count, ArfKit.Font.LABEL, ArfKit.CAPTION, itemX + 18, cellY + 3, 16, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            }
            Component chance = Component.translatable("gui.arffornia.crate.chance", percent(entry.chance()));
            ArfKit.text(graphics, ArfKit.fit(chance, ArfKit.Font.LABEL, ArfKit.CAPTION, w - 4), ArfKit.Font.LABEL, ArfKit.CAPTION, cellX + w / 2f,
                    cellY + 22, ArfTokens.TEXT, TutorialPaint.Align.CENTER);
            if (hovered) {
                tooltip = entryTooltip(entry);
            }
        }

        int footer = top + panelHeight() - 28;
        ArfKit.text(graphics, ArfKit.fit(Component.translatable("gui.arffornia.crate.hint_open"), ArfKit.Font.BODY, ArfKit.CAPTION, inner),
                ArfKit.Font.BODY, ArfKit.CAPTION, x, footer, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        ArfKit.text(graphics, ArfKit.fit(Component.translatable("gui.arffornia.crate.hint_skip"), ArfKit.Font.BODY, ArfKit.CAPTION, inner),
                ArfKit.Font.BODY, ArfKit.CAPTION, x, footer + 12, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        if (tooltip != null) {
            graphics.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    private List<Component> entryTooltip(ClientboundCratePreviewPacket.Entry entry) {
        List<Component> lines = new ArrayList<>(getTooltipFromItem(Minecraft.getInstance(), entry.stack()));
        lines.add(Component.translatable("gui.arffornia.crate.tooltip.chance", percent(entry.chance())).withStyle(ChatFormatting.YELLOW));
        lines.add(entry.minCount() == entry.maxCount()
                ? Component.translatable("gui.arffornia.crate.tooltip.amount", entry.minCount()).withStyle(ChatFormatting.GRAY)
                : Component.translatable("gui.arffornia.crate.tooltip.amount_range", entry.minCount(), entry.maxCount()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("gui.arffornia.crate.rarity." + entry.rarity().getSerializedName()).withStyle(entry.rarity().chatColour()));
        return lines;
    }

    private List<Component> renderCalendar(GuiGraphics graphics, ClientboundCratePreviewPacket.Calendar calendar, int left, int y, int mouseX, int mouseY) {
        List<Component> tooltip = null;
        int count = calendar.week().size();
        int stripWidth = count * DAY_W + (count - 1) * DAY_GAP;
        int x = left + (WIDTH - stripWidth) / 2;
        for (ClientboundCratePreviewPacket.Day day : calendar.week()) {
            boolean done = day.day() <= calendar.dayStreak();
            boolean today = day.day() == calendar.today();
            ArfKit.card(graphics, x, y, DAY_W, DAY_H, false, today ? ArfTokens.ACCENT : 0);
            ArfKit.text(graphics, Component.translatable("gui.arffornia.crate.day_short", day.day()), ArfKit.Font.LABEL, ArfKit.CAPTION, x + DAY_W / 2f - (done ? 5 : 0),
                    y + 3, ArfTokens.TEXT, TutorialPaint.Align.CENTER);
            for (int i = 0; i < Math.min(2, day.contents().size()); i++) {
                ItemStack icon = day.contents().get(i);
                int iconX = x + DAY_W / 2 - 8 + (day.contents().size() > 1 ? (i == 0 ? -8 : 8) : 0);
                graphics.renderItem(icon, iconX, y + 15);
                if (icon.getCount() > 1) {
                    ArfKit.text(graphics, Component.translatable("gui.arffornia.crate.count", icon.getCount()), ArfKit.Font.LABEL, ArfKit.CAPTION, iconX + 8, y + 32, ArfTokens.TEXT,
                            TutorialPaint.Align.CENTER);
                }
            }
            if (done) {
                ArfKit.check(graphics, x + DAY_W / 2f + 8, y + 8.5f, 7, ArfTokens.TEXT_MUTED);
            }
            if (mouseX >= x && mouseX < x + DAY_W && mouseY >= y && mouseY < y + DAY_H) {
                tooltip = dayTooltip(day, done, today);
            }
            x += DAY_W + DAY_GAP;
        }
        Component streak = Component.translatable("gui.arffornia.crate.streak", calendar.dayStreak(), calendar.bestStreak());
        ArfKit.text(graphics, ArfKit.fit(streak, ArfKit.Font.UI, ArfKit.BODY, WIDTH - 16), ArfKit.Font.UI, ArfKit.BODY, left + WIDTH / 2f, y + DAY_H + 6,
                ArfTokens.ACCENT_TEXT, TutorialPaint.Align.CENTER);
        return tooltip;
    }

    private List<Component> dayTooltip(ClientboundCratePreviewPacket.Day day, boolean done, boolean today) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.arffornia.crate.day", day.day()).withStyle(ChatFormatting.WHITE));
        for (ItemStack stack : day.contents()) {
            lines.add(Component.translatable("chat.arffornia.crate.stack", stack.getCount(), stack.getHoverName()).withStyle(ChatFormatting.GRAY));
        }
        if (today) {
            lines.add(Component.translatable("gui.arffornia.crate.today").withStyle(ChatFormatting.GOLD));
        } else if (done) {
            lines.add(Component.translatable("gui.arffornia.crate.claimed").withStyle(ChatFormatting.GREEN));
        }
        return lines;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
