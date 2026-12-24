package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.guide.LineScreen;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The small cards of spec 023: a tour room is ready ({@code Go now} or {@code Later}, with the time it waits), the
 * resume offer after a disconnect ({@code Resume at step N} or {@code Not now}), and {@code Continue} for a step that
 * waits on it. {@code Esc} is the second button.
 */
public class TutorialCardScreen extends Screen {
    public enum Kind {
        ROOM_READY, RESUME, CONFIRM, FRIEND_REQUEST, TELEPORT;

        /** A room is lost with its card, so nothing takes its place; a request comes from another player at any moment and takes no place. */
        boolean mayReplace(Kind open) {
            return this == ROOM_READY || this != FRIEND_REQUEST && open != ROOM_READY;
        }

        /** A key pressed for the card before must not let a stranger into the team. */
        boolean isAcceptedByEnter() {
            return this != FRIEND_REQUEST;
        }
    }

    private final Kind kind;
    private final String tutorial;
    private final Component name;
    private final int step;
    private final int seconds;
    private final long openedAt = Util.getMillis();
    private boolean answered;
    private boolean isShowingLine;
    private int hovered = -1;

    public TutorialCardScreen(Kind kind, String tutorial, Component name, int step, int seconds) {
        super(Component.translatable("gui.arffornia.tutorial.card." + kind.name().toLowerCase(java.util.Locale.ROOT)));
        this.kind = kind;
        this.tutorial = tutorial;
        this.name = name;
        this.step = step;
        this.seconds = seconds;
    }

    /** For the GUI lint: closing it sends no answer. */
    public static TutorialCardScreen forTests(Kind kind, Component name, int seconds) {
        TutorialCardScreen screen = new TutorialCardScreen(kind, "", name, 2, seconds);
        screen.answered = true;
        return screen;
    }

    public Kind kind() {
        return kind;
    }

    boolean isRequestFrom(String player) {
        return kind == Kind.FRIEND_REQUEST && tutorial.equals(player);
    }

    /** The last card of the lesson on a line shows what to build at home, where another would offer to skip. */
    private boolean endsTheLine() {
        return kind == Kind.CONFIRM && tutorial.equals(TutorialUi.FIRST_LINE.toString());
    }

    private boolean isOver() {
        return seconds > 0 && kind != Kind.RESUME && Util.getMillis() - openedAt > seconds * 1000L;
    }

    /** Whether it waited behind another screen for longer than its request or offer lasts. */
    boolean isStale() {
        return kind != Kind.ROOM_READY && isOver();
    }

    private boolean wide() {
        return width >= 560;
    }

    /** The mockup's width, widened when a long French answer pair would run past the edge. */
    private int cardW() {
        int buttons = BrandPaint.blockButtonWidth(primary(), 10) + 6 + BrandPaint.buttonWidth(secondary()) + 8;
        return Math.max(wide() ? 330 : 262, 2 * pad() + buttons);
    }

    private int pad() {
        return wide() ? 14 : 10;
    }

    private float titleSize() {
        return wide() ? 15 : 13;
    }

    private int textW() {
        return cardW() - 2 * pad() - 34 - 8;
    }

    private boolean hasEyebrow() {
        return kind == Kind.ROOM_READY || kind == Kind.RESUME;
    }

    private boolean showsSafe() {
        return kind == Kind.ROOM_READY || kind == Kind.RESUME;
    }

    private boolean waits() {
        return kind == Kind.ROOM_READY && seconds > 0;
    }

    private List<FormattedText> titleLines() {
        return ArfKit.wrap(title, ArfKit.Font.DISPLAY, titleSize(), textW(), 2);
    }

    private List<FormattedText> bodyLines() {
        return ArfKit.wrap(body(), ArfKit.Font.BODY, BrandPaint.SIZE, textW(), 4);
    }

    private int headHeight() {
        return Math.max(34, textHeight());
    }

    private int cardH() {
        int h = pad() + headHeight();
        if (showsSafe() || waits()) {
            h += 10 + 12 + (waits() ? 3 + 3 : 0);
        }
        return h + 8 + 24 + pad();
    }

    private int left() {
        return (width - cardW()) / 2;
    }

    private int top() {
        return (height - cardH()) / 2;
    }

    private Component body() {
        return switch (kind) {
            case ROOM_READY -> Component.translatable("gui.arffornia.tutorial.card.room_ready.line", name);
            case RESUME -> Component.translatable("gui.arffornia.tutorial.card.resume.line", name, step);
            case CONFIRM -> KeyText.expand(name);
            case FRIEND_REQUEST -> Component.translatable("gui.arffornia.tutorial.card.friend_request.line", name);
            case TELEPORT -> Component.translatable("gui.arffornia.tutorial.card.teleport.line", name);
        };
    }

    private Component primary() {
        return switch (kind) {
            case ROOM_READY -> Component.translatable("gui.arffornia.tutorial.card.go");
            case RESUME -> Component.translatable("gui.arffornia.tutorial.card.resume_at", step);
            case CONFIRM -> Component.translatable("gui.arffornia.tutorial.card.continue");
            case FRIEND_REQUEST -> Component.translatable("gui.arffornia.tutorial.card.accept");
            case TELEPORT -> Component.translatable("gui.arffornia.tutorial.card.teleport_go");
        };
    }

    private Component secondary() {
        return switch (kind) {
            case ROOM_READY -> Component.translatable("gui.arffornia.tutorial.card.later");
            case RESUME -> Component.translatable("gui.arffornia.tutorial.card.not_now");
            case CONFIRM -> Component.translatable(endsTheLine() ? "gui.arffornia.guide.line.open" : "gui.arffornia.tutorial.menu.skip_step");
            case FRIEND_REQUEST -> Component.translatable("gui.arffornia.tutorial.card.decline");
            case TELEPORT -> Component.translatable("gui.arffornia.tutorial.card.not_now");
        };
    }

    private int[] buttonRect(int index) {
        int y = top() + cardH() - pad() - 24;
        Component go = primary();
        int goW = BrandPaint.blockButtonWidth(go, 10);
        if (index == 0) {
            return new int[] {left() + pad(), y, goW, 24};
        }
        return new int[] {left() + pad() + goW + 6, y + 3, BrandPaint.buttonWidth(secondary()) + 8, 21};
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        float t = (Util.getMillis() - openedAt) / 1000f;
        if (isOver()) {
            onClose();
            return;
        }
        float appear = TutorialPaint.easeOut(t / 0.3f);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, Math.round((1 - appear) * 8), 0);
        int l = left();
        int tp = top();
        int pad = pad();
        BrandPaint.panel(g, l, tp, cardW(), cardH(), BrandPaint.PANEL);
        int head = headHeight();
        ItemStack icon = kind == Kind.FRIEND_REQUEST || kind == Kind.TELEPORT ? new ItemStack(Items.PLAYER_HEAD)
                : new ItemStack(ModBlocks.SPACE_ELEVATOR.get());
        BrandPaint.tile(g, l + pad, tp + pad + (head - 34) / 2f, 34, true, icon);
        int tx = l + pad + 34 + 8;
        float ty = tp + pad + (head - textHeight()) / 2f;
        if (hasEyebrow()) {
            BrandPaint.eyebrow(g, ArfKit.fit(name, ArfKit.Font.UI, BrandPaint.SIZE, textW() - 15), tx, ty, BrandPaint.ACCENT, true);
            ty += 12;
        }
        int titleLine = Math.round(titleSize() * 1.15f);
        ty += TutorialPaint.lines(g, titleLines(), titleSize(), titleLine, tx, ty, BrandPaint.TEXT, TutorialPaint.Align.LEFT) + 2;
        TutorialPaint.lines(g, bodyLines(), BrandPaint.SIZE, 12, tx, ty, BrandPaint.MUTED, TutorialPaint.Align.LEFT);

        int y = tp + pad + head + 10;
        if (showsSafe() || waits()) {
            if (showsSafe()) {
                BrandPaint.safe(g, Component.translatable("gui.arffornia.tutorial.welcome.safe"), l + pad, y + 1.5f);
            }
            if (waits()) {
                Component remaining = Component.translatable("gui.arffornia.tutorial.card.waits", (int) Math.ceil(Math.max(0, seconds - t)));
                ArfKit.centredText(g, remaining, ArfKit.Font.DISPLAY, BrandPaint.SIZE, l + cardW() - pad, y, 12, BrandPaint.MUTED,
                        TutorialPaint.Align.RIGHT);
                BrandPaint.bar(g, l + pad, y + 15, cardW() - 2 * pad, 3, 1 - Math.min(1, t / seconds), false);
            }
        }
        hovered = -1;
        for (int i = 0; i < 2; i++) {
            int[] r = buttonRect(i);
            boolean hover = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            if (hover) {
                hovered = i;
            }
            if (i == 0) {
                BrandPaint.blockButton(g, r[0], r[1], r[2], r[3], primary(), 10, hover);
            } else {
                BrandPaint.button(g, r[0], r[1], r[2], r[3], secondary(), false, hover, true);
            }
        }
        pose.popPose();
    }

    private int textHeight() {
        return (hasEyebrow() ? 12 : 0) + titleLines().size() * Math.round(titleSize() * 1.15f) + 2 + bodyLines().size() * 12;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && hovered >= 0) {
            answer(hovered == 0);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (kind.isAcceptedByEnter()) {
                answer(true);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && kind == Kind.FRIEND_REQUEST) {
            answer(false);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void answer(boolean yes) {
        if (!yes && endsTheLine()) {
            isShowingLine = true;
            LineScreen.open(this);
            isShowingLine = false;
            return;
        }
        answered = true;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        if (yes) {
            switch (kind) {
                case ROOM_READY -> TutorialClient.request(Request.QUEUE_GO, "");
                case RESUME -> TutorialClient.request(Request.RESUME, tutorial);
                case CONFIRM -> TutorialClient.report("confirm", "");
                case FRIEND_REQUEST -> TutorialClient.request(Request.FRIEND_ACCEPT, tutorial);
                case TELEPORT -> TutorialClient.request(Request.TELEPORT, tutorial);
            }
        } else if (kind == Kind.ROOM_READY) {
            TutorialClient.request(Request.QUEUE_LATER, "");
        } else if (kind == Kind.FRIEND_REQUEST) {
            TutorialClient.request(Request.FRIEND_DECLINE, tutorial);
        } else if (kind == Kind.CONFIRM) {
            TutorialClient.request(Request.SKIP_STEP, "");
        }
        onClose();
    }

    @Override
    public void removed() {
        if (!answered && kind == Kind.ROOM_READY) {
            TutorialClient.request(Request.QUEUE_LATER, "");
        } else if (!answered && kind == Kind.CONFIRM && !isShowingLine) {
            // Nothing offers this card again: closing it with Escape must not leave the step without an end.
            TutorialClient.report("confirm", "");
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
