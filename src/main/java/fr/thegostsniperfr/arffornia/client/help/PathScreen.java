package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket.Contract;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket.Quest;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket.Standing;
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
import java.util.Optional;

/**
 * The paths. Without one, or to change: four ways to play side by side, each with its kit and first titles; the player
 * selects one, reads it, then confirms, so nothing is chosen by a single click. On one: its title, points and next quests.
 */
public final class PathScreen extends FitScreen {
    private static final int CARD_W = 97;
    private static final int GAP = 4;
    private static final int PAD = 8;
    private static final int W = 4 * CARD_W + 3 * GAP + 2 * PAD;
    private static final int BASE_H = 230;
    private static final int CARDS_Y = 42;
    private static final int CARD_H = 152;
    private static final int BUTTON_H = 20;
    private static final int INNER = 5;
    private static final int SLOT = 17;
    private static final int KIT_ROWS = 2;
    private static final int QUESTS_Y = 62;
    private static final int QUEST_H = 43;
    private static final int QUEST_GAP = 2;
    private static final int QUEST_LINES = 3;
    private static final int GAIN_W = 74;
    private static final int CONTRACT_H = 26;

    private ClientboundPathsPacket data;
    private String selected = "";
    private boolean changing;
    private boolean sent;

    public PathScreen(ClientboundPathsPacket data) {
        super(Component.translatable("gui.arffornia.paths.title"));
        this.data = data;
    }

    public void update(ClientboundPathsPacket packet) {
        data = packet;
        sent = false;
        changing = false;
        selected = "";
    }

    /** For the lint shots: the four paths as a player on one sees them. */
    public PathScreen changing(String path) {
        changing = true;
        selected = path;
        return this;
    }

    @Override
    protected void init() {
        fitInit();
    }

    @Override
    protected int naturalWidth() {
        return W + 8;
    }

    @Override
    protected int naturalHeight() {
        return h() + 8;
    }

    /** Taller by the contract's strip where the window allows; elsewhere the strip takes the third quest's place. */
    private int h() {
        return BASE_H + (contract().isPresent() && hasRoomForAll() ? CONTRACT_H + QUEST_GAP : 0);
    }

    private static boolean hasRoomForAll() {
        return FitScale.of(W + 8, BASE_H + CONTRACT_H + QUEST_GAP + 8) >= FitScale.of(W + 8, BASE_H + 8);
    }

    private int shownQuests(Standing mine) {
        return Math.min(mine.quests().size(), contract().isPresent() && !hasRoomForAll() ? 2 : 3);
    }

    private Optional<Contract> contract() {
        return standing().isEmpty() ? Optional.empty() : data.contract();
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - h()) / 2;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), W, h());
    }

    private Optional<Standing> standing() {
        return changing ? Optional.empty() : data.standing();
    }

    private boolean chosen() {
        return data.status() == Status.CHOSEN;
    }

    private boolean canSelect() {
        return standing().isEmpty() && data.status() != Status.UNAVAILABLE;
    }

    private boolean canChoose() {
        return !sent && canSelect() && !selected.isEmpty() && !selected.equals(data.active());
    }

    private boolean canChange() {
        return data.status() != Status.UNAVAILABLE && standing().filter(mine -> mine.switchInSeconds() == 0).isPresent();
    }

    private int[] card(int i) {
        return new int[] {left() + PAD + i * (CARD_W + GAP), top() + CARDS_Y, CARD_W, CARD_H};
    }

    /** The button on the right, or none. */
    private Optional<Component> primary() {
        if (standing().isPresent()) {
            return chosen() ? Optional.of(Component.translatable("gui.arffornia.paths.take_kit"))
                    : canChange() ? Optional.of(Component.translatable("gui.arffornia.paths.change")) : Optional.empty();
        }
        return !canSelect() ? Optional.empty() : Optional.of(PlayerPath.of(selected).<Component>map(path -> Component.translatable("gui.arffornia.paths.choose", path.title()))
                .orElseGet(() -> Component.translatable("gui.arffornia.paths.choose_none")));
    }

    private Component secondary() {
        return Component.translatable(changing ? "gui.arffornia.paths.back" : standing().isPresent() || !canSelect() ? "gui.arffornia.paths.close" : "gui.arffornia.paths.later");
    }

    private int[] primaryBox(Component label) {
        int w = BrandPaint.buttonWidth(label);
        return new int[] {left() + W - PAD - w, top() + h() - 8 - BUTTON_H, w, BUTTON_H};
    }

    private int[] secondaryBox() {
        return new int[] {left() + PAD, top() + h() - 8 - BUTTON_H, BrandPaint.buttonWidth(secondary()), BUTTON_H};
    }

    private static boolean inside(double x, double y, int[] box) {
        return x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3];
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        BrandPaint.panel(g, left(), top(), W, h(), BrandPaint.PANEL);
        ItemStack tooltip = ItemStack.EMPTY;
        if (standing().isPresent()) {
            drawStanding(g, standing().get());
        } else {
            tooltip = drawChoice(g, mouseX, mouseY);
        }
        int[] s = secondaryBox();
        BrandPaint.button(g, s[0], s[1], s[2], s[3], secondary(), false, inside(mouseX, mouseY, s), true);
        if (!changing) {
            ArfKit.centredText(g, Component.translatable("gui.arffornia.paths.reopen", Component.translatable("gui.arffornia.paths.button")), ArfKit.Font.BODY, BrandPaint.SIZE,
                    s[0] + s[2] + 8, s[1], s[3], BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        }
        primary().ifPresent(label -> {
            int[] p = primaryBox(label);
            boolean mainThing = standing().isEmpty() || chosen();
            BrandPaint.button(g, p[0], p[1], p[2], p[3], label, mainThing, inside(mouseX, mouseY, p), standing().isPresent() || canChoose());
        });
        if (!tooltip.isEmpty()) {
            g.renderTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ the four paths

    private Component lead() {
        if (changing) {
            return Component.translatable("gui.arffornia.paths.lead_change", PlayerPath.of(data.active()).orElseThrow().title());
        }
        if (data.status() == Status.TOO_SOON) {
            return Component.translatable("gui.arffornia.paths.lead_too_soon");
        }
        return Component.translatable(data.status() == Status.UNAVAILABLE ? "gui.arffornia.paths.lead_unavailable" : "gui.arffornia.paths.lead");
    }

    /** @return the kit item under the mouse */
    private ItemStack drawChoice(GuiGraphics g, int mouseX, int mouseY) {
        int x = left() + PAD;
        ArfKit.text(g, changing ? Component.translatable("gui.arffornia.paths.change") : title, ArfKit.Font.DISPLAY, 14, x, top() + 8, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.text(g, ArfKit.fit(lead(), ArfKit.Font.BODY, BrandPaint.SIZE, W - 2 * PAD), ArfKit.Font.BODY, BrandPaint.SIZE, x, top() + 27,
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
        return tooltip;
    }

    private ItemStack drawCard(GuiGraphics g, PlayerPath path, ClientboundPathsPacket.Offer offer, int[] box, int mouseX, int mouseY) {
        boolean on = path.key().equals(selected);
        BrandPaint.row(g, box[0], box[1], box[2], box[3], on, canSelect() && inside(mouseX, mouseY, box));
        int x = box[0] + INNER;
        int inner = box[2] - 2 * INNER;
        int y = box[1] + 6;
        BrandPaint.tile(g, x, y + 2, 20, on, path.icon());
        ArfKit.centredText(g, ArfKit.fit(path.title(), ArfKit.Font.DISPLAY, 12, inner - 24), ArfKit.Font.DISPLAY, 12, x + 24, y, 24, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        y += 28;
        List<FormattedText> line = ArfKit.wrap(path.line(), ArfKit.Font.BODY, BrandPaint.SIZE, inner, 3);
        TutorialPaint.lines(g, line, BrandPaint.SIZE, 11, x, y, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        y += 3 * 11 + 4;
        if (path.key().equals(data.active())) {
            ArfKit.text(g, Component.translatable("gui.arffornia.paths.current"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.ACCENT, TutorialPaint.Align.LEFT);
            return ItemStack.EMPTY;
        }
        List<ItemStack> kit = offer.started() ? List.of() : offer.kit();
        if (offer.started() || !kit.isEmpty()) {
            ArfKit.text(g, Component.translatable(offer.started() ? "gui.arffornia.paths.started" : "gui.arffornia.paths.kit"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        }
        y += 11;
        ItemStack over = ItemStack.EMPTY;
        int columns = inner / SLOT;
        for (int i = 0; i < Math.min(kit.size(), KIT_ROWS * columns); i++) {
            ItemStack stack = kit.get(i);
            int slotX = x + i % columns * SLOT;
            int slotY = y + i / columns * SLOT;
            g.renderItem(stack, slotX, slotY);
            g.renderItemDecorations(font, stack, slotX, slotY);
            if (inside(mouseX, mouseY, new int[] {slotX, slotY, 16, 16})) {
                over = stack;
            }
        }
        y += KIT_ROWS * SLOT + 2;
        if (offer.titles().size() > 1) {
            ArfKit.text(g, Component.translatable("gui.arffornia.paths.titles"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            Component titles = Component.translatable("gui.arffornia.paths.titles.then", offer.titles().get(0), offer.titles().get(1));
            TutorialPaint.lines(g, ArfKit.wrap(titles, ArfKit.Font.BODY, BrandPaint.SIZE, inner, 2), BrandPaint.SIZE, 10, x, y + 10, BrandPaint.TEXT,
                    TutorialPaint.Align.LEFT);
        }
        return over;
    }

    // ------------------------------------------------------------------ the player's path

    private void drawStanding(GuiGraphics g, Standing mine) {
        int x = left() + PAD;
        int right = left() + W - PAD;
        PlayerPath path = PlayerPath.of(data.active()).orElse(PlayerPath.WORKSHOP);
        BrandPaint.tile(g, x, top() + 8, 28, true, path.icon());
        Component name = mine.title().getString().isEmpty() ? path.title() : mine.title();
        ArfKit.text(g, name, ArfKit.Font.DISPLAY, 14, x + 36, top() + 8, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        boolean known = mine.level() > 0;
        ArfKit.text(g, known ? Component.translatable("gui.arffornia.paths.level", path.title(), mine.level()) : Component.translatable("gui.arffornia.paths.current"), ArfKit.Font.BODY, BrandPaint.SIZE, x + 36, top() + 26,
                BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        if (known) {
            drawPoints(g, mine, x, right);
        }

        ArfKit.text(g, Component.translatable(mine.quests().isEmpty() ? "gui.arffornia.paths.no_quest" : chosen() ? mine.xp() > 0 ? "gui.arffornia.paths.lead_chosen_ahead" : "gui.arffornia.paths.lead_chosen" : "gui.arffornia.paths.quests"),
                ArfKit.Font.LABEL, BrandPaint.SIZE, x, top() + 50, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        for (int i = 0; i < shownQuests(mine); i++) {
            drawQuest(g, mine.quests().get(i), x, top() + QUESTS_Y + i * (QUEST_H + QUEST_GAP), i == 0);
        }
        contract().ifPresent(contract -> drawContract(g, contract, x, top() + QUESTS_Y + (hasRoomForAll() ? 3 : 2) * (QUEST_H + QUEST_GAP)));
        if (!chosen() && (mine.switchInSeconds() > 0 || data.status() == Status.UNAVAILABLE)) {
            Component note = data.status() == Status.UNAVAILABLE ? Component.translatable("gui.arffornia.paths.unavailable_short") : changeIn(mine.switchInSeconds());
            ArfKit.centredText(g, note, ArfKit.Font.BODY, BrandPaint.SIZE, right, top() + h() - 8 - BUTTON_H, BUTTON_H, BrandPaint.MUTED,
                    TutorialPaint.Align.RIGHT);
        }
    }

    private void drawPoints(GuiGraphics g, Standing mine, int x, int right) {
        boolean last = mine.nextLevelXp() == 0;
        ArfKit.text(g, last ? Component.translatable("gui.arffornia.paths.xp_last", mine.xp()) : Component.translatable("gui.arffornia.paths.xp", mine.xp(), mine.nextLevelXp()),
                ArfKit.Font.STRONG, 10, right, top() + 10, BrandPaint.TEXT, TutorialPaint.Align.RIGHT);
        nextTitle(mine.level()).ifPresent(next -> ArfKit.text(g, Component.translatable("gui.arffornia.paths.next_title", next), ArfKit.Font.BODY, BrandPaint.SIZE,
                right, top() + 26, BrandPaint.MUTED, TutorialPaint.Align.RIGHT));
        BrandPaint.bar(g, x, top() + 40, W - 2 * PAD, 5, last ? 1 : Math.min(1, mine.xp() / (float) mine.nextLevelXp()), false);
    }

    private Optional<Component> nextTitle(int level) {
        return data.offers().stream().filter(offer -> offer.path().equals(data.active()) && level < offer.titles().size()).map(offer -> offer.titles().get(level)).findFirst();
    }

    private static Component changeIn(int seconds) {
        return seconds < 3600 ? Component.translatable("gui.arffornia.paths.change_in_minutes", Math.ceilDiv(seconds, 60))
                : Component.translatable("gui.arffornia.paths.change_in_hours", Math.ceilDiv(seconds, 3600));
    }

    private static void drawQuest(GuiGraphics g, Quest quest, int x, int y, boolean first) {
        int w = W - 2 * PAD;
        BrandPaint.row(g, x, y, w, QUEST_H, first, false);
        BrandPaint.tile(g, x + 6, y + (QUEST_H - 21) / 2f, 21, first, quest.icon());
        int textX = x + 34;
        int textW = w - 34 - GAIN_W - 12;
        List<FormattedText> description = ArfKit.wrap(quest.description(), ArfKit.Font.BODY, BrandPaint.SIZE, textW, QUEST_LINES);
        int lineH = description.size() == QUEST_LINES ? 9 : 10;
        float textY = y + (QUEST_H - 12 - description.size() * lineH) / 2f;
        ArfKit.text(g, ArfKit.fit(quest.name(), ArfKit.Font.STRONG, 10, textW), ArfKit.Font.STRONG, 10, textX, textY, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, description, BrandPaint.SIZE, lineH, textX, textY + 12, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        int right = x + w - 8;
        boolean counted = quest.target() > 1;
        int gainY = y + (counted ? 5 : 11);
        ArfKit.text(g, Component.translatable("gui.arffornia.paths.gain", quest.gain().xp()), ArfKit.Font.STRONG, BrandPaint.SIZE, right, gainY, BrandPaint.GOLD, TutorialPaint.Align.RIGHT);
        ArfKit.text(g, Component.translatable("gui.arffornia.paths.gain_arffs", quest.gain().arffs()), ArfKit.Font.BODY, BrandPaint.SIZE, right, gainY + 11, BrandPaint.GOLD,
                TutorialPaint.Align.RIGHT);
        if (counted) {
            Component count = Component.translatable("gui.arffornia.paths.progress", quest.progress(), quest.target());
            ArfKit.text(g, count, ArfKit.Font.BODY, BrandPaint.SIZE, right, y + 29, BrandPaint.TEXT, TutorialPaint.Align.RIGHT);
            float barW = GAIN_W - ArfKit.width(count, ArfKit.Font.BODY, BrandPaint.SIZE) - 6;
            BrandPaint.bar(g, right - GAIN_W, y + 32, barW, 4, quest.progress() / (float) quest.target(), false);
        }
    }

    private static void drawContract(GuiGraphics g, Contract contract, int x, int y) {
        int w = W - 2 * PAD;
        BrandPaint.row(g, x, y, w, CONTRACT_H, false, false);
        BrandPaint.tile(g, x + 6, y + (CONTRACT_H - 20) / 2f, 20, false, contract.icon());
        int textX = x + 34;
        int right = x + w - 8;
        Component together = Component.translatable("gui.arffornia.paths.contract.together", contract.delivered(), contract.goal());
        Component mine = contract.progress() == contract.target() ? Component.translatable("gui.arffornia.paths.contract.done")
                : Component.translatable("gui.arffornia.paths.contract.share", contract.progress(), contract.target());
        float textW = right - textX - 8 - Math.max(ArfKit.width(together, ArfKit.Font.BODY, BrandPaint.SIZE), ArfKit.width(mine, ArfKit.Font.BODY, BrandPaint.SIZE));
        boolean isReached = contract.delivered() >= contract.goal();
        ArfKit.text(g, Component.translatable(isReached ? "gui.arffornia.paths.contract.reached" : "gui.arffornia.paths.contract"), ArfKit.Font.LABEL, BrandPaint.SIZE, textX, y + 3,
                isReached ? BrandPaint.TEXT : BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        ArfKit.text(g, ArfKit.fit(contract.task(), ArfKit.Font.STRONG, 10, (int) textW), ArfKit.Font.STRONG, 10, textX, y + 13, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.text(g, together, ArfKit.Font.BODY, BrandPaint.SIZE, right, y + 3, BrandPaint.MUTED, TutorialPaint.Align.RIGHT);
        ArfKit.text(g, mine, ArfKit.Font.BODY, BrandPaint.SIZE, right, y + 14, BrandPaint.TEXT, TutorialPaint.Align.RIGHT);
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.fitClicked(mouseX, mouseY, button);
        }
        if (inside(mouseX, mouseY, secondaryBox())) {
            click();
            if (changing) {
                changing = false;
            } else {
                onClose();
            }
            return true;
        }
        if (primary().isPresent() && inside(mouseX, mouseY, primaryBox(primary().get())) && (standing().isPresent() || canChoose())) {
            click();
            confirm();
            return true;
        }
        for (int i = 0; canSelect() && i < data.offers().size(); i++) {
            if (inside(mouseX, mouseY, card(i))) {
                click();
                selected = data.offers().get(i).path();
                return true;
            }
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    private void confirm() {
        if (standing().isEmpty()) {
            sent = true;
            TutorialClient.request(Request.PATH_CHOICE, selected);
        } else if (chosen()) {
            minecraft.getConnection().sendCommand(Arffornia.CLAIM_REWARD_COMMAND.getString().substring(1));
            onClose();
        } else {
            changing = true;
            selected = "";
        }
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
