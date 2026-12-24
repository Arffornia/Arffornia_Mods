package fr.thegostsniperfr.arffornia.client.report;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.report.ReportText;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;

import java.util.List;

/** The sentence of a problem report: wrapped, in the kit's font, with vanilla's caret, selection and clipboard keys. */
final class ReportField extends AbstractWidget {
    private static final int INSET = 6;
    private static final int LINE = 12;
    private static final float SIZE = ArfKit.BODY;
    private static final int SELECTION = 0x80FF7300;

    private final TextFieldHelper keys;
    private final Runnable changed;
    private String text;
    private List<TextLines.Line> lines;

    ReportField(int x, int y, int width, int height, String initial, Runnable changed) {
        super(x, y, width, height, Component.translatable("gui.arffornia.report.field"));
        this.text = initial;
        this.changed = changed;
        Minecraft mc = Minecraft.getInstance();
        this.keys = new TextFieldHelper(() -> text, this::set, this::clipboard, TextFieldHelper.createClipboardSetter(mc),
                candidate -> candidate.length() <= ReportText.MAX_MESSAGE);
        this.keys.setCursorToEnd();
    }

    private String clipboard() {
        int selected = Math.abs(keys.getCursorPos() - keys.getSelectionPos());
        return TextLines.pasted(TextFieldHelper.getClipboardContents(Minecraft.getInstance()), ReportText.MAX_MESSAGE - text.length() + selected);
    }

    String text() {
        return text;
    }

    private void set(String value) {
        text = value;
        lines = null;
        changed.run();
    }

    private static float widthOf(String part) {
        return ArfKit.width(Component.translatable("gui.arffornia.report.typed", part), ArfKit.Font.BODY, SIZE);
    }

    private List<TextLines.Line> lines() {
        if (lines == null) {
            lines = TextLines.wrap(text, width - 2 * INSET, ReportField::widthOf);
        }
        return lines;
    }

    private int visibleLines() {
        return (height - 2 * INSET) / LINE;
    }

    /** The first drawn line: the caret's line is always in view. */
    private int firstLine() {
        return Math.max(0, TextLines.lineOf(lines(), keys.getCursorPos()) - visibleLines() + 1);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ArfKit.framed(g, getX(), getY(), width, height, 3, 3, 3, 3, isFocused() ? BrandPaint.ACCENT : BrandPaint.CONTROL_EDGE, ArfKit.WELL);
        if (text.isEmpty()) {
            TutorialPaint.lines(g, ArfKit.wrap(Component.translatable("gui.arffornia.report.placeholder"), ArfKit.Font.BODY, SIZE, width - 2 * INSET, 2),
                    SIZE, LINE, getX() + INSET, getY() + INSET, BrandPaint.DIM, TutorialPaint.Align.LEFT);
        }
        int first = firstLine();
        int from = Math.min(keys.getCursorPos(), keys.getSelectionPos());
        int to = Math.max(keys.getCursorPos(), keys.getSelectionPos());
        int caretLine = TextLines.lineOf(lines(), keys.getCursorPos());
        for (int i = first; i < Math.min(lines().size(), first + visibleLines()); i++) {
            TextLines.Line line = lines().get(i);
            float x = getX() + INSET;
            int y = getY() + INSET + (i - first) * LINE;
            int selectedFrom = Math.max(from, line.start());
            int selectedTo = Math.min(to, line.end());
            if (selectedFrom < selectedTo) {
                g.fill((int) (x + widthOf(text.substring(line.start(), selectedFrom))), y - 1,
                        (int) Math.ceil(x + widthOf(text.substring(line.start(), selectedTo))), y + LINE - 1, SELECTION);
            }
            if (line.end() > line.start()) {
                ArfKit.text(g, Component.translatable("gui.arffornia.report.typed", text.substring(line.start(), line.end())), ArfKit.Font.BODY, SIZE, x, y,
                        ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            }
            if (active && isFocused() && i == caretLine && Util.getMillis() / 500 % 2 == 0) {
                int caret = (int) (x + widthOf(text.substring(line.start(), keys.getCursorPos())));
                g.fill(caret, y - 1, caret + 1, y + LINE - 2, ArfTokens.TEXT);
            }
        }
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        moveCaret((int) ((mouseY - getY() - INSET) / LINE) + firstLine(), mouseX - getX() - INSET, false);
    }

    private void moveCaret(int row, double x, boolean keepsSelection) {
        List<TextLines.Line> lines = lines();
        int index = Math.clamp(row, 0, lines.size() - 1);
        TextLines.Line line = lines.get(index);
        int last = TextLines.lastCaret(lines, index);
        int position = line.start();
        while (position < last && widthOf(text.substring(line.start(), position + 1)) <= x) {
            position++;
        }
        keys.setCursorPos(position, keepsSelection);
    }

    @Override
    public boolean charTyped(char typed, int modifiers) {
        return active && isFocused() && StringUtil.isAllowedChatCharacter(typed) && keys.charTyped(typed);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!active || !isFocused()) {
            return false;
        }
        if (keyCode == InputConstants.KEY_UP || keyCode == InputConstants.KEY_DOWN) {
            int row = TextLines.lineOf(lines(), keys.getCursorPos());
            double x = widthOf(text.substring(lines().get(row).start(), keys.getCursorPos()));
            moveCaret(row + (keyCode == InputConstants.KEY_UP ? -1 : 1), x, Screen.hasShiftDown());
            return true;
        }
        return keys.keyPressed(keyCode);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
        output.add(NarratedElementType.HINT, Component.translatable("gui.arffornia.report.typed", text));
    }
}
