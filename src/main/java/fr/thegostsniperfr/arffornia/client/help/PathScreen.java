package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket.Status;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.paths.PlayerPath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The meeting: four ways to play side by side, what each is about, its kit and its first goal. The player selects one,
 * reads it, then confirms; nothing is chosen by a single click.
 */
public final class PathScreen extends FitScreen {
    private static final int CARD_W = 112;
    private static final int GAP = 6;
    private static final int PAD = 12;
    private static final int W = 4 * CARD_W + 3 * GAP + 2 * PAD;
    private static final int H = 236;
    private static final int CARDS_Y = 48;
    private static final int CARD_H = 146;
    private static final int BUTTON_H = 20;
    private static final int INNER = 7;

    private ClientboundPathsPacket data;
    private String selected;
    private boolean sent;

    public PathScreen(ClientboundPathsPacket data) {
        super(Component.translatable("gui.arffornia.paths.title"));
        this.data = data;
        this.selected = data.active();
    }

    public void update(ClientboundPathsPacket packet) {
        data = packet;
        sent = false;
        if (!packet.active().isEmpty()) {
            selected = packet.active();
        }
    }

    @Override
    protected void init() {
        fitInit();
    }

    @Override
    protected int naturalWidth() {
        return W + 16;
    }

    @Override
    protected int naturalHeight() {
        return H + 16;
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

    private boolean chosen() {
        return data.status() == Status.CHOSEN;
    }

    private boolean canChoose() {
        return !sent && data.active().isEmpty() && data.status() != Status.UNAVAILABLE && !selected.isEmpty();
    }

    private int[] card(int i) {
        return new int[] {left() + PAD + i * (CARD_W + GAP), top() + CARDS_Y, CARD_W, CARD_H};
    }

    private Component primary() {
        if (chosen()) {
            return Component.translatable("gui.arffornia.paths.take_kit");
        }
        return PlayerPath.of(selected).<Component>map(path -> Component.translatable("gui.arffornia.paths.choose", path.title()))
                .orElseGet(() -> Component.translatable("gui.arffornia.paths.choose_none"));
    }

    private Component secondary() {
        return Component.translatable(chosen() || !data.active().isEmpty() ? "gui.arffornia.paths.close" : "gui.arffornia.paths.later");
    }

    private int[] primaryBox() {
        int w = BrandPaint.buttonWidth(primary());
        return new int[] {left() + W - PAD - w, top() + H - 10 - BUTTON_H, w, BUTTON_H};
    }

    private int[] secondaryBox() {
        return new int[] {left() + PAD, top() + H - 10 - BUTTON_H, BrandPaint.buttonWidth(secondary()), BUTTON_H};
    }

    private static boolean inside(double x, double y, int[] box) {
        return x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3];
    }

    private Component lead() {
        return switch (data.status()) {
            case OPEN -> Component.translatable(data.active().isEmpty() ? "gui.arffornia.paths.lead" : "gui.arffornia.paths.lead_active");
            case CHOSEN -> Component.translatable("gui.arffornia.paths.lead_chosen");
            case TOO_SOON -> Component.translatable("gui.arffornia.paths.lead_too_soon");
            case UNAVAILABLE -> Component.translatable("gui.arffornia.paths.lead_unavailable");
        };
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        BrandPaint.panel(g, x, y, W, H, BrandPaint.PANEL);
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, 14, x + PAD, y + 10, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.text(g, ArfKit.fit(lead(), ArfKit.Font.BODY, BrandPaint.SIZE, W - 2 * PAD), ArfKit.Font.BODY, BrandPaint.SIZE, x + PAD, y + 30,
                BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        ItemStack tooltip = ItemStack.EMPTY;
        for (int i = 0; i < data.offers().size(); i++) {
            ClientboundPathsPacket.Offer offer = data.offers().get(i);
            PlayerPath path = PlayerPath.of(offer.path()).orElse(null);
            if (path != null) {
                ItemStack over = drawCard(g, path, offer, card(i), mouseX, mouseY);
                tooltip = over.isEmpty() ? tooltip : over;
            }
        }
        int[] s = secondaryBox();
        BrandPaint.button(g, s[0], s[1], s[2], s[3], secondary(), false, inside(mouseX, mouseY, s), true);
        if (chosen() || data.active().isEmpty() && data.status() != Status.UNAVAILABLE) {
            int[] p = primaryBox();
            BrandPaint.button(g, p[0], p[1], p[2], p[3], primary(), true, inside(mouseX, mouseY, p), chosen() || canChoose());
        }
        if (!tooltip.isEmpty()) {
            g.renderTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    /** @return the kit item under the mouse */
    private ItemStack drawCard(GuiGraphics g, PlayerPath path, ClientboundPathsPacket.Offer offer, int[] box, int mouseX, int mouseY) {
        boolean on = path.key().equals(selected);
        boolean selectable = data.active().isEmpty() && data.status() != Status.UNAVAILABLE;
        BrandPaint.row(g, box[0], box[1], box[2], box[3], on, selectable && inside(mouseX, mouseY, box));
        int x = box[0] + INNER;
        int inner = box[2] - 2 * INNER;
        int y = box[1] + 8;
        BrandPaint.tile(g, x, y, 24, on, path.goalIcon());
        ArfKit.centredText(g, ArfKit.fit(path.title(), ArfKit.Font.DISPLAY, 12, inner - 30), ArfKit.Font.DISPLAY, 12, x + 30, y, 24, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        y += 31;
        List<FormattedText> line = ArfKit.wrap(path.line(), ArfKit.Font.BODY, BrandPaint.SIZE, inner, 3);
        TutorialPaint.lines(g, line, BrandPaint.SIZE, 11, x, y, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        y += 3 * 11 + 5;
        if (!offer.kit().isEmpty()) {
            ArfKit.text(g, Component.translatable("gui.arffornia.paths.kit"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.DIM, TutorialPaint.Align.LEFT);
        }
        y += 11;
        ItemStack over = ItemStack.EMPTY;
        int shown = Math.min(offer.kit().size(), inner / 18);
        for (int i = 0; i < shown; i++) {
            ItemStack stack = offer.kit().get(i);
            int slotX = x + i * 18;
            g.renderItem(stack, slotX, y);
            g.renderItemDecorations(font, stack, slotX, y);
            if (inside(mouseX, mouseY, new int[] {slotX, y, 16, 16})) {
                over = stack;
            }
        }
        y += 22;
        ArfKit.text(g, Component.translatable("gui.arffornia.paths.first_goal"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.DIM,
                TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, ArfKit.wrap(path.goal(), ArfKit.Font.BODY, BrandPaint.SIZE, inner, 2), BrandPaint.SIZE, 11, x, y + 11, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        return over;
    }

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.fitClicked(mouseX, mouseY, button);
        }
        if (inside(mouseX, mouseY, secondaryBox())) {
            click();
            onClose();
            return true;
        }
        if (chosen() && inside(mouseX, mouseY, primaryBox())) {
            click();
            minecraft.getConnection().sendCommand(Arffornia.CLAIM_REWARD_COMMAND.getString().substring(1));
            onClose();
            return true;
        }
        if (canChoose() && inside(mouseX, mouseY, primaryBox())) {
            click();
            sent = true;
            TutorialClient.request(Request.PATH_CHOICE, selected);
            return true;
        }
        if (data.active().isEmpty() && data.status() != Status.UNAVAILABLE) {
            for (int i = 0; i < data.offers().size(); i++) {
                if (inside(mouseX, mouseY, card(i))) {
                    click();
                    selected = data.offers().get(i).path();
                    return true;
                }
            }
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
