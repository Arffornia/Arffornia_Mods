package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The answer of the benchmark: the level that suits this computer, the figures behind it, and a button to copy them. */
final class RocketBenchScreen extends FitScreen {
    private static final int W = 372, PAD = 12, ROW = 20, HEAD = 58, TABLE = 14;
    private static final float SMALL = 8;
    private static final int[] COLUMNS = {150, 220, 290};

    private final RocketBench.Result result;

    RocketBenchScreen(RocketBench.Result result) {
        super(Component.translatable("gui.arffornia.bench.title"));
        this.result = result;
    }

    @Override
    protected int naturalWidth() {
        return W + 16;
    }

    @Override
    protected int naturalHeight() {
        return panelH() + 8;
    }

    private boolean noted() {
        return !result.smooth() || result.capped();
    }

    private int panelH() {
        return HEAD + TABLE + result.rows().size() * ROW + (noted() ? 16 : 0) + 34 + ArfKit.BUTTON_H + PAD;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - panelH()) / 2;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), W, panelH());
    }

    @Override
    protected void init() {
        fitInit();
        int y = top() + panelH() - PAD - ArfKit.BUTTON_H, x = left() + PAD;
        Component use = Component.translatable("gui.arffornia.bench.use", RocketBench.name(result.advised()));
        Component copy = Component.translatable("gui.arffornia.bench.copy"), close = Component.translatable("gui.arffornia.bench.close");
        int useW = ArfKit.buttonWidth(use), copyW = ArfKit.buttonWidth(copy), closeW = ArfKit.buttonWidth(close);
        addRenderableWidget(new ArfButton(x, y, copyW, ArfKit.BUTTON_H, copy, ArfKit.Variant.PRIMARY, button -> {
            minecraft.keyboardHandler.setClipboard(result.text());
            button.setMessage(Component.translatable("gui.arffornia.bench.copied"));
        }));
        addRenderableWidget(new ArfButton(x + copyW + 6, y, useW, ArfKit.BUTTON_H, use, ArfKit.Variant.SECONDARY, button -> {
            ClientConfig.ROCKET_QUALITY.set(ClientConfig.RocketQualityChoice.valueOf(result.advised().name()));
            ClientConfig.ROCKET_QUALITY.save();
            onClose();
        }));
        addRenderableWidget(new ArfButton(left() + W - PAD - closeW, y, closeW, ArfKit.BUTTON_H, close, ArfKit.Variant.GHOST, button -> onClose()));
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        int x = left(), y = top();
        ArfKit.panel(g, x, y, W, panelH());
        ArfKit.header(g, x + PAD, y + 10, W - 2 * PAD, title, null);
        ArfKit.text(g, ArfKit.fit(Component.translatable("gui.arffornia.bench.advice", RocketBench.name(result.advised())), ArfKit.Font.STRONG, ArfKit.TITLE, W - 2 * PAD),
                ArfKit.Font.STRONG, ArfKit.TITLE, x + PAD, y + 34, ArfTokens.ACCENT, TutorialPaint.Align.LEFT);
        int at = y + HEAD;
        column(g, "gui.arffornia.bench.average", x + COLUMNS[0], at);
        column(g, "gui.arffornia.bench.low", x + COLUMNS[1], at);
        column(g, "gui.arffornia.bench.card", x + COLUMNS[2], at);
        at += TABLE;
        for (RocketBench.Row row : result.rows()) {
            boolean advised = row.level() == result.advised();
            if (advised) {
                g.fill(x + PAD - 4, at, x + W - PAD + 4, at + ROW, ArfTokens.SURFACE_RAISED);
            }
            Component name = row.level() == null ? Component.translatable("gui.arffornia.bench.without") : RocketBench.name(row.level());
            cell(g, name, x + PAD, at, advised);
            cell(g, Component.translatable("gui.arffornia.bench.value", RocketBench.whole(row.average())), x + COLUMNS[0], at, advised);
            cell(g, Component.translatable("gui.arffornia.bench.value", RocketBench.whole(row.low())), x + COLUMNS[1], at, advised);
            cell(g, row.level() == null ? Component.empty() : Component.translatable("gui.arffornia.bench.value_ms", RocketBench.millis(row.gpu())), x + COLUMNS[2], at, advised);
            at += ROW;
        }
        at += 6;
        if (noted()) {
            small(g, Component.translatable(result.capped() ? "gui.arffornia.bench.capped" : "gui.arffornia.bench.not_smooth"), x + PAD, at);
            at += 16;
        }
        small(g, result.machine(), x + PAD, at);
        if (result.file() != null) {
            small(g, Component.translatable("gui.arffornia.bench.file", "arffornia/" + result.file().getFileName()), x + PAD, at + 12);
        }
        renderables.forEach(widget -> widget.render(g, mouseX, mouseY, partialTick));
    }

    private static void column(GuiGraphics g, String key, int x, int y) {
        ArfKit.label(g, Component.translatable(key), x, y, 68);
    }

    private static void cell(GuiGraphics g, Component text, int x, int y, boolean strong) {
        ArfKit.centredText(g, text, strong ? ArfKit.Font.STRONG : ArfKit.Font.BODY, ArfKit.BODY, x, y, ROW, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
    }

    private static void small(GuiGraphics g, Component text, int x, int y) {
        ArfKit.text(g, ArfKit.fit(text, ArfKit.Font.BODY, SMALL, W - 2 * PAD), ArfKit.Font.BODY, SMALL, x, y, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
