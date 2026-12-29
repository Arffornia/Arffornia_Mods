package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Join a friend (spec 023): the online players; picking one sends them a team request. Once they accept, the server
 * offers one teleport to them.
 */
public class FriendScreen extends Screen {
    private static final int W = 300;
    private static final int ROW_H = 24;

    private final List<PlayerInfo> players = new ArrayList<>();
    private double scroll;
    private int hovered = -1;

    public FriendScreen() {
        super(Component.translatable("gui.arffornia.tutorial.friend.title"));
    }

    @Override
    protected void init() {
        players.clear();
        if (minecraft.getConnection() != null && minecraft.player != null) {
            minecraft.getConnection().getOnlinePlayers().stream()
                    .filter(info -> !info.getProfile().getId().equals(minecraft.player.getUUID()))
                    .sorted(Comparator.comparing(info -> info.getProfile().getName().toLowerCase(java.util.Locale.ROOT)))
                    .forEach(players::add);
        }
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(8, height / 2 - 110);
    }

    private int bottom() {
        return Math.min(height - 8, height / 2 + 110);
    }

    private int listTop() {
        return top() + 56;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int l = left();
        TutorialPaint.panel(g, l, top(), l + W, bottom());
        TutorialPaint.text(g, title, "display", 13, l + 12, top() + 11, TutorialPaint.INK, TutorialPaint.Align.LEFT);
        List<FormattedText> lines = TutorialPaint.wrap(Component.translatable("gui.arffornia.tutorial.friend.line"), "body", 7.5f, W - 24, 2);
        TutorialPaint.lines(g, lines, 7.5f, 9, l + 12, top() + 29, TutorialPaint.MUTED, TutorialPaint.Align.LEFT);
        hovered = -1;
        int listBottom = bottom() - 10;
        if (players.isEmpty()) {
            List<FormattedText> empty = TutorialPaint.wrap(Component.translatable("gui.arffornia.tutorial.friend.nobody"), "body", 8, W - 40, 3);
            TutorialPaint.lines(g, empty, 8, 10, l + W / 2f, listTop() + 20, TutorialPaint.MUTED, TutorialPaint.Align.CENTER);
            return;
        }
        g.enableScissor(l, listTop(), l + W, listBottom);
        for (int i = 0; i < players.size(); i++) {
            int y = listTop() + i * (ROW_H + 3) - (int) scroll;
            if (y + ROW_H < listTop() || y > listBottom) {
                continue;
            }
            PlayerInfo info = players.get(i);
            boolean hover = mouseX >= l + 10 && mouseX < l + W - 10 && mouseY >= Math.max(y, listTop()) && mouseY < Math.min(y + ROW_H, listBottom);
            if (hover) {
                hovered = i;
            }
            g.fill(l + 10, y, l + W - 10, y + ROW_H, hover ? 0xFF4A2414 : TutorialPaint.CARD);
            g.renderOutline(l + 10, y, W - 20, ROW_H, hover ? TutorialPaint.HOT : BrandPaint.ROW_EDGE);
            PlayerFaceRenderer.draw(g, info.getSkin(), l + 18, y + 4, 16);
            TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.friend.name", info.getProfile().getName()), "ui", 9, l + 42, y + 8,
                    TutorialPaint.INK, TutorialPaint.Align.LEFT);
            Component ask = Component.translatable("gui.arffornia.tutorial.friend.ask");
            TutorialPaint.text(g, ask, "ui", 8, l + W - 18, y + 8.5f, hover ? TutorialPaint.PEACH : TutorialPaint.FAINT, TutorialPaint.Align.RIGHT);
        }
        g.disableScissor();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && hovered >= 0) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            TutorialClient.request(Request.FRIEND, players.get(hovered).getProfile().getId().toString());
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, players.size() * (ROW_H + 3) - (bottom() - 10 - listTop()));
        scroll = Mth.clamp(scroll - scrollY * 20, 0, max);
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
