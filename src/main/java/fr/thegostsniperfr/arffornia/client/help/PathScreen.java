package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.client.tutorial.KeyText;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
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
    private static final int H = 230;
    private static final int CARDS_Y = 50;
    private static final int CARD_H = 146;
    private static final int BUTTON_H = 20;
    private static final int INNER = 3;
    private static final int LINES = 3;
    private static final int KIT_ROWS = 2;
    private static final int QUESTS_Y = 62;
    private static final int QUEST_H = 43;
    private static final int QUEST_GAP = 2;
    private static final int QUEST_LINES = 3;
    private static final int GAIN_W = 74;

    private ClientboundPathsPacket data;
    private String selected = "";
    private boolean changing;
    private boolean sent;
    private boolean hasPicked;

    public PathScreen(ClientboundPathsPacket data) {
        super(Component.translatable("gui.arffornia.paths.title"));
        this.data = data;
        completeFollowed();
    }

    /** A quest picked in the help comes without its text, which only this screen gets; one of the path just left is over. */
    private void completeFollowed() {
        boolean isNewPath = data.status() == Status.CHOSEN || data.status() == Status.RETURNED;
        if (isNewPath && Followed.current() != null && Followed.current().show() == Show.PATHS
                && data.standing().stream().flatMap(mine -> mine.quests().stream()).noneMatch(PathScreen::isFollowed)) {
            Followed.follow(null);
        }
        data.standing().stream().flatMap(mine -> mine.quests().stream()).filter(quest -> isFollowed(quest) && Followed.current().how() == null).findFirst()
                .ifPresent(quest -> Followed.follow(followed(quest)));
    }

    public void update(ClientboundPathsPacket packet) {
        data = packet;
        hasPicked = false;
        completeFollowed();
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

    private boolean kitWaits() {
        return standing().filter(Standing::kitWaits).isPresent();
    }

    /** The button on the right, or none. */
    private Optional<Component> primary() {
        if (standing().isPresent()) {
            return kitWaits() ? Optional.of(Component.translatable("gui.arffornia.paths.take_kit"))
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
        return new int[] {left() + W - PAD - w, top() + H - 8 - BUTTON_H, w, BUTTON_H};
    }

    /** Changing path beside a waiting kit; right after the choice it would only confuse. */
    private Optional<int[]> changeBox() {
        if (!kitWaits() || chosen() || !canChange()) {
            return Optional.empty();
        }
        int w = BrandPaint.buttonWidth(Component.translatable("gui.arffornia.paths.change"));
        return Optional.of(new int[] {primaryBox(primary().orElseThrow())[0] - 6 - w, top() + H - 8 - BUTTON_H, w, BUTTON_H});
    }

    private int[] secondaryBox() {
        return new int[] {left() + PAD, top() + H - 8 - BUTTON_H, BrandPaint.buttonWidth(secondary()), BUTTON_H};
    }

    private static boolean inside(double x, double y, int[] box) {
        return x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3];
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        BrandPaint.panel(g, left(), top(), W, H, BrandPaint.PANEL);
        ItemStack tooltip = ItemStack.EMPTY;
        if (standing().isPresent()) {
            drawStanding(g, standing().get(), mouseX, mouseY);
        } else {
            tooltip = drawChoice(g, mouseX, mouseY);
        }
        int[] s = secondaryBox();
        BrandPaint.button(g, s[0], s[1], s[2], s[3], secondary(), false, inside(mouseX, mouseY, s), true);
        changeBox().ifPresent(box -> BrandPaint.button(g, box[0], box[1], box[2], box[3], Component.translatable("gui.arffornia.paths.change"), false, inside(mouseX, mouseY, box), true));
        if (!changing && (chosen() || !kitWaits())) {
            ArfKit.centredText(g, KeyText.expand(Component.translatable("gui.arffornia.paths.reopen", Component.translatable("gui.arffornia.paths.button"))), ArfKit.Font.BODY, BrandPaint.SIZE,
                    s[0] + s[2] + 8, s[1], s[3], BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        }
        primary().ifPresent(label -> {
            int[] p = primaryBox(label);
            boolean mainThing = standing().isEmpty() || kitWaits();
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
        TutorialPaint.lines(g, ArfKit.wrap(lead(), ArfKit.Font.BODY, BrandPaint.SIZE, W - 2 * PAD, 2), BrandPaint.SIZE, 11, x, top() + 26, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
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
        int y = box[1] + 3;
        BrandPaint.tile(g, x, y + 2, 20, on, path.icon());
        ArfKit.centredText(g, ArfKit.fit(path.title(), ArfKit.Font.DISPLAY, 12, inner - 24), ArfKit.Font.DISPLAY, 12, x + 24, y, 24, BrandPaint.TEXT,
                TutorialPaint.Align.LEFT);
        y += 26;
        List<FormattedText> line = ArfKit.wrap(path.line(), ArfKit.Font.BODY, BrandPaint.SIZE, inner, LINES);
        TutorialPaint.lines(g, line, BrandPaint.SIZE, 10, x, y, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        y += LINES * 10 + 2;
        if (path.key().equals(data.active())) {
            ArfKit.text(g, Component.translatable("gui.arffornia.paths.current"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.ACCENT, TutorialPaint.Align.LEFT);
            return ItemStack.EMPTY;
        }
        List<ItemStack> kit = offer.started() ? List.of() : offer.kit();
        if (offer.started() || !kit.isEmpty()) {
            ArfKit.text(g, Component.translatable(offer.started() ? "gui.arffornia.paths.started" : "gui.arffornia.paths.kit"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.GOLD, TutorialPaint.Align.LEFT);
        }
        y += 11;
        ItemStack over = ItemStack.EMPTY;
        int columns = (inner - 1) / ArfKit.SLOT;
        for (int i = 0; i < Math.min(kit.size(), KIT_ROWS * columns); i++) {
            ItemStack stack = kit.get(i);
            int slotX = x + 1 + i % columns * ArfKit.SLOT;
            int slotY = y + 2 + i / columns * ArfKit.SLOT;
            ArfKit.slot(g, slotX, slotY, BrandPaint.LINE);
            g.renderItem(stack, slotX, slotY);
            g.renderItemDecorations(font, stack, slotX, slotY);
            if (inside(mouseX, mouseY, new int[] {slotX, slotY, 16, 16})) {
                over = stack;
            }
        }
        y += KIT_ROWS * ArfKit.SLOT + 5;
        if (offer.titles().size() > 1) {
            ArfKit.text(g, Component.translatable("gui.arffornia.paths.titles"), ArfKit.Font.LABEL, BrandPaint.SIZE, x, y, BrandPaint.GOLD, TutorialPaint.Align.LEFT);
            Component titles = Component.translatable("gui.arffornia.paths.titles.then", offer.titles().get(0), offer.titles().get(1));
            TutorialPaint.lines(g, ArfKit.wrap(titles, ArfKit.Font.BODY, BrandPaint.SIZE, inner, 2), BrandPaint.SIZE, 10, x, y + 10, BrandPaint.TEXT,
                    TutorialPaint.Align.LEFT);
        }
        return over;
    }

    // ------------------------------------------------------------------ the player's path

    private int[] quest(int i) {
        return new int[] {left() + PAD, top() + QUESTS_Y + i * (QUEST_H + QUEST_GAP), W - 2 * PAD, QUEST_H};
    }

    private static boolean isFollowed(Quest quest) {
        return Followed.current() != null && Followed.current().title().getString().equals(quest.name().getString());
    }

    private void drawStanding(GuiGraphics g, Standing mine, int mouseX, int mouseY) {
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
                ArfKit.Font.LABEL, BrandPaint.SIZE, x, top() + 50, BrandPaint.GOLD, TutorialPaint.Align.LEFT);
        for (int i = 0; i < mine.quests().size(); i++) {
            drawQuest(g, mine.quests().get(i), quest(i), isFollowed(mine.quests().get(i)), inside(mouseX, mouseY, quest(i)));
        }
        if (!chosen() && (mine.switchInSeconds() > 0 || data.status() == Status.UNAVAILABLE)) {
            Component note = data.status() == Status.UNAVAILABLE ? Component.translatable("gui.arffornia.paths.unavailable_short") : changeIn(mine.switchInSeconds());
            float noteRight = primary().map(label -> primaryBox(label)[0] - 8).orElse(right);
            ArfKit.centredText(g, note, ArfKit.Font.BODY, BrandPaint.SIZE, noteRight, top() + H - 8 - BUTTON_H, BUTTON_H, BrandPaint.MUTED,
                    TutorialPaint.Align.RIGHT);
        }
    }

    private void drawPoints(GuiGraphics g, Standing mine, int x, int right) {
        boolean last = mine.nextLevelXp() == 0;
        ArfKit.text(g, last ? Component.translatable("gui.arffornia.paths.xp_last", mine.xp()) : Component.translatable("gui.arffornia.paths.xp", mine.xp(), mine.nextLevelXp()),
                ArfKit.Font.STRONG, 10, right, top() + 10, BrandPaint.TEXT, TutorialPaint.Align.RIGHT);
        nextTitle(mine.level()).ifPresent(next -> ArfKit.text(g, Component.translatable("gui.arffornia.paths.next_title", next), ArfKit.Font.BODY, BrandPaint.SIZE,
                right, top() + 26, BrandPaint.MUTED, TutorialPaint.Align.RIGHT));
        BrandPaint.bar(g, x, top() + 40, W - 2 * PAD, 5, last ? 1 : Math.min(1, mine.xp() / (float) mine.nextLevelXp()));
    }

    private Optional<Component> nextTitle(int level) {
        return data.offers().stream().filter(offer -> offer.path().equals(data.active()) && level < offer.titles().size()).map(offer -> offer.titles().get(level)).findFirst();
    }

    private static Component changeIn(int seconds) {
        return seconds < 3600 ? Component.translatable("gui.arffornia.paths.change_in_minutes", Math.ceilDiv(seconds, 60))
                : Component.translatable("gui.arffornia.paths.change_in_hours", Math.ceilDiv(seconds, 3600));
    }

    private static void drawQuest(GuiGraphics g, Quest quest, int[] box, boolean first, boolean hovered) {
        int x = box[0], y = box[1], w = box[2];
        BrandPaint.row(g, x, y, w, QUEST_H, first, hovered);
        BrandPaint.tile(g, x + 6, y + (QUEST_H - 21) / 2f, 21, first, quest.icon());
        int textX = x + 34;
        int textW = w - 34 - GAIN_W - 12;
        List<FormattedText> whole = ArfKit.wrap(KeyText.expand(quest.description()), ArfKit.Font.BODY, BrandPaint.SIZE, textW, QUEST_LINES);
        // What is missing comes first in the player's mind: a long text gives it the room instead of being cut.
        List<FormattedText> description = quest.missing().isPresent() && whole.size() == QUEST_LINES ? List.of() : whole;
        int lines = description.size() + (quest.missing().isPresent() ? 1 : 0);
        int lineH = lines == QUEST_LINES ? 9 : 10;
        float textY = y + (QUEST_H - 12 - lines * lineH) / 2f;
        ArfKit.text(g, ArfKit.fit(quest.name(), ArfKit.Font.STRONG, 10, textW), ArfKit.Font.STRONG, 10, textX, textY, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, description, BrandPaint.SIZE, lineH, textX, textY + 12, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        quest.missing().ifPresent(what -> ArfKit.text(g, ArfKit.fit(what, ArfKit.Font.STRONG, BrandPaint.SIZE, textW), ArfKit.Font.STRONG, BrandPaint.SIZE, textX,
                textY + 12 + description.size() * lineH, BrandPaint.ACCENT, TutorialPaint.Align.LEFT));
        int right = x + w - 8;
        boolean counted = quest.target() > 1;
        int gainY = y + (counted ? 5 : 11);
        ArfKit.text(g, Component.translatable("gui.arffornia.paths.gain", quest.gain().xp()), ArfKit.Font.STRONG, BrandPaint.SIZE, right, gainY, BrandPaint.GOLD, TutorialPaint.Align.RIGHT);
        ArfKit.text(g, Component.translatable("gui.arffornia.paths.gain_arffs", quest.gain().arffs()), ArfKit.Font.BODY, BrandPaint.SIZE, right, gainY + 11, BrandPaint.GOLD,
                TutorialPaint.Align.RIGHT);
        if (counted) {
            Component count = Component.translatable("gui.arffornia.paths.progress", quest.progress(), quest.target());
            ArfKit.text(g, count, ArfKit.Font.UI, BrandPaint.SIZE, right, y + 29, BrandPaint.TEXT, TutorialPaint.Align.RIGHT);
            float barW = GAIN_W - ArfKit.width(count, ArfKit.Font.UI, BrandPaint.SIZE) - 6;
            BrandPaint.bar(g, right - GAIN_W, y + 32, barW, 4, quest.progress() / (float) quest.target());
        }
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
        if (changeBox().filter(box -> inside(mouseX, mouseY, box)).isPresent()) {
            click();
            startChanging();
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
        List<Quest> quests = standing().map(Standing::quests).orElse(List.of());
        for (int i = 0; i < quests.size(); i++) {
            if (inside(mouseX, mouseY, quest(i))) {
                click();
                hasPicked = true;
                Followed.follow(isFollowed(quests.get(i)) ? null : followed(quests.get(i)));
                return true;
            }
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    private static Followed followed(Quest quest) {
        return new Followed(quest.name(), quest.description(), Show.PATHS, quest.name().getString());
    }

    /** A new path leaves its first quest on screen, however the player closes this: it is what to do next. */
    @Override
    public void onClose() {
        if (chosen() && !hasPicked && Followed.current() == null) {
            standing().stream().flatMap(mine -> mine.quests().stream()).findFirst().ifPresent(quest -> Followed.follow(followed(quest)));
        }
        super.onClose();
    }

    private void confirm() {
        if (standing().isEmpty()) {
            sent = true;
            TutorialClient.request(Request.PATH_CHOICE, selected);
        } else if (kitWaits()) {
            minecraft.getConnection().sendCommand(Arffornia.CLAIM_REWARD_COMMAND.getString().substring(1));
            onClose();
        } else {
            startChanging();
        }
    }

    private void startChanging() {
        changing = true;
        selected = "";
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
