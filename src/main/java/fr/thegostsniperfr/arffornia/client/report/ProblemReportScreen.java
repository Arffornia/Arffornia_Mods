package fr.thegostsniperfr.arffornia.client.report;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundProblemReportResultPacket;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Status;
import fr.thegostsniperfr.arffornia.report.ReportText;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/** {@code /bug}: one sentence, an optional picture of the game, and what is sent with it, in words. */
public final class ProblemReportScreen extends FitScreen {
    private static final int W = 312;
    private static final int H = 226;
    private static final int PAD = 10;
    private static final int FIELD_Y = 42;
    private static final int FIELD_H = 60;
    private static final int CHECK_Y = 108;
    private static final int CHECK_H = 14;
    private static final int SENT_WITH_Y = 128;
    private static final int LINE = 11;
    private static final int STATUS_Y = H - 42;

    private enum Phase { WRITING, SENDING, SENT }

    private String text;
    private boolean withPicture;
    private Phase phase = Phase.WRITING;
    /** Set by a click on Send with the box ticked: the picture is taken in the next frame, before this screen is drawn. */
    private boolean takesPicture;
    private UUID reportId = UUID.randomUUID();
    private Component notice = Component.empty();
    private int number;
    private ReportField field;
    private ArfButton send;

    public ProblemReportScreen(String text) {
        super(Component.translatable("gui.arffornia.report.title"));
        this.text = text;
    }

    /** For the GUI lint: the screen after the server's answer. */
    public static ProblemReportScreen forTests(String text, Status status, int value) {
        ProblemReportScreen screen = new ProblemReportScreen(text);
        screen.withPicture = true;
        screen.result(new ClientboundProblemReportResultPacket(screen.reportId, status, value));
        return screen;
    }

    @Override
    protected int naturalWidth() {
        return W + 8;
    }

    @Override
    protected int naturalHeight() {
        return H + 8;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), W, H);
    }

    @Override
    protected void init() {
        fitInit();
        int buttonY = top() + H - PAD - ArfKit.BUTTON_H;
        Component closeLabel = Component.translatable(phase == Phase.WRITING ? "gui.arffornia.report.cancel" : "gui.arffornia.report.close");
        if (phase == Phase.SENT) {
            int w = ArfKit.buttonWidth(closeLabel);
            addRenderableWidget(new ArfButton(left() + W - PAD - w, buttonY, w, ArfKit.BUTTON_H, closeLabel, ArfKit.Variant.PRIMARY, b -> onClose()));
            return;
        }
        field = addRenderableWidget(new ReportField(left() + PAD, top() + FIELD_Y, W - 2 * PAD, FIELD_H, text, this::typed));
        addRenderableWidget(new PictureBox(left() + PAD, top() + CHECK_Y, W - 2 * PAD));
        addRenderableWidget(new ArfButton(left() + PAD, buttonY, ArfKit.buttonWidth(closeLabel), ArfKit.BUTTON_H, closeLabel, ArfKit.Variant.SECONDARY,
                b -> onClose()));
        Component sendLabel = Component.translatable("gui.arffornia.report.send");
        int w = ArfKit.buttonWidth(sendLabel);
        send = addRenderableWidget(new ArfButton(left() + W - PAD - w, buttonY, w, ArfKit.BUTTON_H, sendLabel, ArfKit.Variant.PRIMARY, b -> submit()));
        refresh();
    }

    /** Vanilla goes to the second widget after a Tab or an arrow key: here the box that adds the picture. */
    @Override
    protected void setInitialFocus() {
        if (phase == Phase.SENT) {
            super.setInitialFocus();
        } else {
            setInitialFocus(field);
        }
    }

    private void typed() {
        text = field.text();
        // An edited sentence is another report: the website would answer the old number for the same id.
        reportId = UUID.randomUUID();
        refresh();
    }

    private void refresh() {
        field.active = phase == Phase.WRITING;
        send.active = phase == Phase.WRITING && ReportText.message(text) != null;
    }

    private void submit() {
        if (phase != Phase.WRITING || ReportText.message(text) == null) {
            return;
        }
        phase = Phase.SENDING;
        notice = Component.translatable("gui.arffornia.report.sending");
        // "Cancel" would promise too much from here on.
        rebuildWidgets();
        if (withPicture) {
            takesPicture = true;
        } else {
            ProblemReportClient.send(reportId, text, null);
        }
    }

    /** False when the answer is about another report. */
    boolean result(ClientboundProblemReportResultPacket packet) {
        if (!packet.id().equals(reportId) || phase == Phase.SENT) {
            return false;
        }
        phase = packet.status() == Status.SENT ? Phase.SENT : Phase.WRITING;
        number = packet.value();
        notice = switch (packet.status()) {
            case SENT -> Component.empty();
            case LIMIT -> Component.translatable("gui.arffornia.report.limit", packet.value());
            case WAIT -> Component.translatable("gui.arffornia.report.wait");
            case FAILED -> Component.translatable("gui.arffornia.report.failed");
        };
        if (minecraft != null) {
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) && getFocused() == field && field != null) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (takesPicture) {
            takesPicture = false;
            g.flush();
            ProblemReportClient.send(reportId, text, Screenshot.takeScreenshot(minecraft.getMainRenderTarget()));
        }
        super.fitRender(g, mouseX, mouseY, partialTick);
        int x = left() + PAD;
        int inner = W - 2 * PAD;
        if (phase == Phase.SENT) {
            ArfKit.text(g, Component.translatable("gui.arffornia.report.number", number), ArfKit.Font.DISPLAY, ArfKit.DISPLAY, left() + W / 2f, top() + 84,
                    BrandPaint.GOLD, TutorialPaint.Align.CENTER);
            TutorialPaint.lines(g, ArfKit.wrap(Component.translatable("gui.arffornia.report.thanks"), ArfKit.Font.BODY, ArfKit.BODY, inner - 20, 3), ArfKit.BODY, 12,
                    left() + W / 2f, top() + 106, BrandPaint.TEXT, TutorialPaint.Align.CENTER);
            return;
        }
        ArfKit.text(g, ArfKit.fit(Component.translatable("gui.arffornia.report.lead"), ArfKit.Font.BODY, ArfKit.CAPTION, inner), ArfKit.Font.BODY, ArfKit.CAPTION,
                x, top() + 28, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        ArfKit.lines(g, ArfKit.wrap(Component.translatable("gui.arffornia.report.sent_with"), ArfKit.Font.BODY, ArfKit.CAPTION, inner, 5), ArfKit.CAPTION, LINE,
                x, top() + SENT_WITH_Y, BrandPaint.MUTED);
        ArfKit.text(g, ArfKit.fit(notice, ArfKit.Font.STRONG, ArfKit.CAPTION, inner), ArfKit.Font.STRONG, ArfKit.CAPTION, x, top() + STATUS_Y,
                phase == Phase.SENDING ? BrandPaint.TEXT : ArfKit.DANGER_TEXT, TutorialPaint.Align.LEFT);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ArfKit.panel(g, left(), top(), W, H);
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, ArfKit.DISPLAY, left() + PAD, top() + 10, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** The unticked box: no picture leaves without this click. */
    private final class PictureBox extends AbstractButton {
        PictureBox(int x, int y, int width) {
            super(x, y, width, CHECK_H, Component.translatable("gui.arffornia.report.picture"));
        }

        @Override
        public void onPress() {
            if (phase == Phase.WRITING) {
                withPicture = !withPicture;
            }
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            ArfKit.framed(g, getX(), getY() + 1, 12, 12, 2, 2, 2, 2, isHoveredOrFocused() ? BrandPaint.ACCENT : BrandPaint.CONTROL_EDGE, ArfKit.WELL);
            if (withPicture) {
                ArfKit.check(g, getX() + 6, getY() + 7, 8, BrandPaint.ACCENT);
            }
            ArfKit.centredText(g, ArfKit.fit(getMessage(), ArfKit.Font.BODY, ArfKit.BODY, width - 18), ArfKit.Font.BODY, ArfKit.BODY, getX() + 18, getY(), CHECK_H,
                    BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE,
                    Component.translatable(withPicture ? "narration.checkbox.usage.focused.uncheck" : "narration.checkbox.usage.focused.check"));
            defaultButtonNarrationText(output);
        }
    }
}
