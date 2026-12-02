package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The small cards of spec 023: a tour room is ready ({@code Go now} or {@code Later}, with the time it waits), the
 * resume offer after a disconnect ({@code Resume at step N} or {@code Not now}), and {@code Continue} for a step that
 * waits on it. {@code Esc} is the second button.
 */
public class TutorialCardScreen extends Screen {
    public enum Kind { ROOM_READY, RESUME, CONFIRM, FRIEND_REQUEST, TELEPORT }

    private static final int W = 260;
    private static final int H = 112;

    private final Kind kind;
    private final String tutorial;
    private final Component name;
    private final int step;
    private final int seconds;
    private final long openedAt = Util.getMillis();
    private boolean answered;
    private int hovered = -1;

    public TutorialCardScreen(Kind kind, String tutorial, Component name, int step, int seconds) {
        super(Component.translatable("gui.arffornia.tutorial.card." + kind.name().toLowerCase(java.util.Locale.ROOT)));
        this.kind = kind;
        this.tutorial = tutorial;
        this.name = name;
        this.step = step;
        this.seconds = seconds;
    }

    public Kind kind() {
        return kind;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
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
            case CONFIRM -> Component.translatable("gui.arffornia.tutorial.menu.skip_step");
            case FRIEND_REQUEST -> Component.translatable("gui.arffornia.tutorial.card.decline");
            case TELEPORT -> Component.translatable("gui.arffornia.tutorial.card.not_now");
        };
    }

    private int[] buttonRect(int index) {
        int bw = (W - 36) / 2;
        return new int[] {left() + 14 + index * (bw + 8), top() + H - 30, bw, 18};
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        float t = (Util.getMillis() - openedAt) / 1000f;
        if ((kind == Kind.ROOM_READY || kind == Kind.FRIEND_REQUEST) && t > seconds && seconds > 0) {
            onClose();
            return;
        }
        float appear = TutorialPaint.easeOut(t / 0.3f);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2f, height / 2f, 0);
        pose.scale(0.94f + 0.06f * appear, 0.94f + 0.06f * appear, 1);
        pose.translate(-width / 2f, -height / 2f, 0);
        int l = left();
        int tp = top();
        TutorialPaint.panel(g, l, tp, l + W, tp + H);
        TutorialPaint.hexPlate(g, l + 30, tp + 34, 34, true, 0.4f + 0.3f * (float) Math.sin(t * 3));
        TutorialPaint.item(g, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), l + 30, tp + 34, 20);
        TutorialPaint.text(g, title, "display", 12, l + 54, tp + 14, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        List<FormattedText> lines = TutorialPaint.wrap(body(), "body", 8, W - 68, 3);
        TutorialPaint.lines(g, lines, 8, 10, l + 54, tp + 32, TutorialPaint.SOFT, TutorialPaint.Align.LEFT);
        if (kind == Kind.ROOM_READY && seconds > 0) {
            float left = 1 - Math.min(1, t / seconds);
            TitlePainter.roundedBar(g, l + 14, tp + H - 38, (W - 28), 3, 0xFF3A2C3E);
            TitlePainter.roundedBar(g, l + 14, tp + H - 38, Math.max(3, (W - 28) * left), 3, TutorialPaint.TEAL);
            Component remaining = Component.translatable("gui.arffornia.tutorial.card.waits", (int) Math.ceil(seconds - t));
            TutorialPaint.text(g, remaining, "label", 6.5f, l + W - 14, tp + H - 47, TutorialPaint.FAINT, TutorialPaint.Align.RIGHT);
        }
        hovered = -1;
        for (int i = 0; i < 2; i++) {
            int[] r = buttonRect(i);
            boolean hover = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            if (hover) {
                hovered = i;
            }
            if (i == 0) {
                g.fillGradient(r[0], r[1], r[0] + r[2], r[1] + r[3], hover ? 0xFFFFB36B : 0xFFFF8C2E, hover ? 0xFFE86400 : 0xFFC85400);
            } else {
                g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], hover ? 0xFF6D5A72 : TutorialPaint.RIM);
                g.fill(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1, hover ? 0xFF3A2C3E : 0xFF1E1520);
            }
            TutorialPaint.text(g, i == 0 ? primary() : secondary(), "ui", 8.5f, r[0] + r[2] / 2f, r[1] + 5, i == 0 ? 0xFF1A0900 : TutorialPaint.SOFT,
                    TutorialPaint.Align.CENTER);
        }
        pose.popPose();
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
            answer(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void answer(boolean yes) {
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
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
