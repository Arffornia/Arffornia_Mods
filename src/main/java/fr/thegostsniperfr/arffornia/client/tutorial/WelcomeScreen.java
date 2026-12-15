package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.screen.title.TitleBrand;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import net.minecraft.client.Minecraft;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Supplier;

/**
 * The welcome screen of spec 023 (direction A of the 2026-12-15 mockups), once on first join over the spawn view: the tour, the rules on one page, joining a
 * friend, or building. {@code Esc} closes it without choosing: a tip says the tutorial key and {@code /tutorial} bring the
 * choices back (the menu's Start tab), and the Tutorial chip stays until the player starts a tutorial or closes it.
 */
public class WelcomeScreen extends FitScreen {
    /** One path of the card; {@code choice} is what the server records. */
    public record Path(String choice, Supplier<ItemStack> icon, String key, boolean recommended, Runnable then) {
    }

    static final List<Path> PATHS = List.of(
            new Path("tour", () -> new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), "tour", true, () -> Minecraft.getInstance().setScreen(null)),
            new Path("rules", () -> new ItemStack(Items.TARGET), "rules", false,
                    () -> Minecraft.getInstance().setScreen(new TutorialMenuScreen(null, "rules"))),
            new Path("friend", () -> new ItemStack(Items.PLAYER_HEAD), "friend", false,
                    () -> Minecraft.getInstance().setScreen(new FriendScreen())),
            new Path("build", () -> new ItemStack(Items.BRICKS), "build", false, () -> {
                Minecraft.getInstance().setScreen(null);
                TutorialGuide.open("getting-started/building.md");
            }));

    private final long openedAt = Util.getMillis();
    private boolean chosen;
    private int hovered = -1;

    public WelcomeScreen() {
        super(Component.translatable("gui.arffornia.tutorial.welcome.title"));
    }

    /** For the GUI lint: closing it neither answers the server nor shows the closed tip. */
    public static WelcomeScreen forTests() {
        WelcomeScreen screen = new WelcomeScreen();
        screen.chosen = true;
        return screen;
    }

    @Override
    protected void init() {
        fitInit();
    }

    @Override
    protected int naturalWidth() {
        return 420;
    }

    @Override
    protected int naturalHeight() {
        return 236;
    }

    /** Direction A of the mockups: the launcher's poster on the left, the other choices in a panel on the right. */
    private record Layout(boolean wide, int heroX, int heroW, int altX, int altW, int top, int wordSize, float question, int rowPad, int rowGap,
                          int altPad, int footY) {
    }

    private Layout layout() {
        // Wide only when the hero column, a 20 px gutter and the options panel fit between the margins.
        boolean wide = width - 2 * 44 >= 280 + 20 + 250;
        int margin = wide ? 44 : 16;
        int span = Math.min(width - 2 * margin, wide ? 600 : 400);
        int heroW = wide ? 280 : 192;
        int altW = wide ? 250 : 196;
        int x = (width - span) / 2;
        int heroH = heroHeight(wide, heroW);
        int footGap = wide ? 26 : 12;
        int block = Math.max(heroH, altHeight(wide, altW)) + footGap + 13;
        int top = Math.max(8, (height - block) / 2);
        return new Layout(wide, x, heroW, x + span - altW, altW, top, wide ? 42 : 27, wide ? 15 : 12, wide ? 7 : 5, wide ? 6 : 4, wide ? 10 : 7,
                top + Math.max(heroH, altHeight(wide, altW)) + footGap);
    }

    @Override
    protected ToastClearance.Area panel() {
        Layout l = layout();
        return new ToastClearance.Area(l.heroX(), l.top(), l.altX() + l.altW() - l.heroX(), l.footY() + 13 - l.top());
    }

    private static Component tourSub() {
        return Component.translatable("gui.arffornia.tutorial.welcome.tour.sub", Component.translatable("gui.arffornia.tutorial.welcome.tour.time"));
    }

    private static boolean subOnOneLine(int heroW) {
        Component badge = Component.translatable("gui.arffornia.tutorial.welcome.recommended");
        return BrandPaint.badgeWidth(badge) + 5 + ArfKit.width(tourSub(), ArfKit.Font.BODY, BrandPaint.SIZE) <= heroW;
    }

    private static int heroHeight(boolean wide, int heroW) {
        int word = wide ? 42 : 27;
        return 9 + 6 + word + 9 + (wide ? 27 : 23) + 30 + 9 + (subOnOneLine(heroW) ? 12 : 12 + 4 + 12) + 6 + 10;
    }

    private static List<FormattedText> rowLines(Path path, int textW) {
        return ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.welcome." + path.key() + ".line"), ArfKit.Font.BODY, BrandPaint.SIZE, textW, 3);
    }

    private static int rowTextW(boolean wide, int altW) {
        int pad = wide ? 10 : 7;
        int rowPad = wide ? 8 : 6;
        return altW - 2 * pad - 2 * rowPad - 24 - 7 - (wide ? 40 : 0);
    }

    private static int rowHeight(boolean wide, int altW, Path path) {
        int rowPad = wide ? 7 : 5;
        int text = 13 + rowLines(path, rowTextW(wide, altW)).size() * 11;
        return Math.max(24, text) + 2 * rowPad;
    }

    private static int altHeight(boolean wide, int altW) {
        int pad = wide ? 10 : 7;
        int h = pad + 9 + 6;
        for (int i = 1; i < PATHS.size(); i++) {
            h += rowHeight(wide, altW, PATHS.get(i)) + (i > 1 ? (wide ? 6 : 4) : 0);
        }
        return h + pad;
    }

    private int[] heroButton(Layout l) {
        Component label = Component.translatable("gui.arffornia.tutorial.welcome." + PATHS.get(0).key());
        int y = l.top() + 9 + 6 + l.wordSize() + 9 + (l.wide() ? 27 : 23);
        return new int[] {l.heroX(), y, BrandPaint.blockButtonWidth(label, 12), 30};
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        float t = (Util.getMillis() - openedAt) / 1000f;
        float appear = TutorialPaint.easeOut(t / 0.45f);
        BrandPaint.hGradient(g, 0, 0, width * 0.55f, height, 0xEB0E090F, 0xB30E090F);
        BrandPaint.hGradient(g, width * 0.55f, 0, width * 0.45f + 1, height, 0xB30E090F, 0x8C0E090F);
        Layout l = layout();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, Math.round((1 - appear) * 10), 0);
        hovered = -1;

        int x = l.heroX();
        int y = l.top();
        BrandPaint.eyebrow(g, Component.translatable("gui.arffornia.tutorial.welcome.eyebrow", TitleBrand.SEASON), x, y, BrandPaint.ACCENT, true);
        y += 9 + 6;
        BrandPaint.logo(g, x, y, l.wordSize());
        BrandPaint.wordmark(g, Component.translatable("gui.arffornia.brand.wordmark"), x + l.wordSize() + 7, y, l.wordSize());
        y += l.wordSize() + 9;
        ArfKit.text(g, title, ArfKit.Font.DISPLAY, l.question(), x, y, BrandPaint.TEXT, TutorialPaint.Align.LEFT);

        int[] b = heroButton(l);
        boolean heroHover = inside(mouseX, mouseY, b);
        if (heroHover) {
            hovered = 0;
        }
        BrandPaint.blockButton(g, b[0], b[1], b[2], b[3], Component.translatable("gui.arffornia.tutorial.welcome." + PATHS.get(0).key()), 12, heroHover);
        y = b[1] + b[3] + 9;
        Component badge = Component.translatable("gui.arffornia.tutorial.welcome.recommended");
        int bw = BrandPaint.badge(g, badge, x, y, BrandPaint.GOLD, BrandPaint.ORANGE);
        if (subOnOneLine(l.heroW())) {
            ArfKit.centredText(g, tourSub(), ArfKit.Font.BODY, BrandPaint.SIZE, x + bw + 5, y, 12, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            y += 12;
        } else {
            y += 16;
            ArfKit.centredText(g, tourSub(), ArfKit.Font.BODY, BrandPaint.SIZE, x, y, 12, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
            y += 12;
        }
        BrandPaint.safe(g, Component.translatable("gui.arffornia.tutorial.welcome.safe"), x, y + 6);

        int ax = l.altX();
        int ay = l.top() + (l.wide() ? 16 : 4);
        int ah = altHeight(l.wide(), l.altW());
        BrandPaint.panel(g, ax, ay, l.altW(), ah, BrandPaint.GLASS);
        BrandPaint.eyebrow(g, Component.translatable("gui.arffornia.tutorial.welcome.or"), ax + l.altPad() + 2, ay + l.altPad(), BrandPaint.DIM, false);
        int ry = ay + l.altPad() + 9 + 6;
        for (int i = 1; i < PATHS.size(); i++) {
            Path path = PATHS.get(i);
            int rh = rowHeight(l.wide(), l.altW(), path);
            int[] r = {ax + l.altPad(), ry, l.altW() - 2 * l.altPad(), rh};
            boolean hover = inside(mouseX, mouseY, r);
            if (hover) {
                hovered = i;
            }
            drawRow(g, l, path, r, hover);
            ry += rh + l.rowGap();
        }

        Component escKey = Component.translatable("gui.arffornia.tutorial.welcome.esc");
        Component esc = Component.translatable("gui.arffornia.tutorial.welcome.later", KeyText.key(TutorialKeys.MENU.getName()));
        int capW = BrandPaint.kbd(g, escKey, x, l.footY(), BrandPaint.TEXT);
        ArfKit.centredText(g, ArfKit.fit(esc, ArfKit.Font.BODY, BrandPaint.SIZE, l.altX() + l.altW() - x - capW - 5), ArfKit.Font.BODY, BrandPaint.SIZE,
                x + capW + 5, l.footY(), 11, BrandPaint.MUTED, TutorialPaint.Align.LEFT);
        pose.popPose();
    }

    private static boolean inside(int mouseX, int mouseY, int[] r) {
        return mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
    }

    private void drawRow(GuiGraphics g, Layout l, Path path, int[] r, boolean hover) {
        BrandPaint.row(g, r[0], r[1], r[2], r[3], false, hover);
        int pad = l.rowPad();
        int tx = r[0] + (l.wide() ? 8 : 6) + 24 + 7;
        BrandPaint.tile(g, r[0] + (l.wide() ? 8 : 6), r[1] + (r[3] - 24) / 2f, 24, false, path.icon().get());
        String base = "gui.arffornia.tutorial.welcome." + path.key();
        float nameSize = l.wide() ? 11 : 10;
        Component time = Component.translatable(base + ".time");
        int nameW = r[0] + r[2] - tx - (l.wide() ? 8 + (int) Math.ceil(ArfKit.width(time, ArfKit.Font.DISPLAY, BrandPaint.SIZE)) + 6 : 6);
        ArfKit.text(g, ArfKit.fit(Component.translatable(base), ArfKit.Font.DISPLAY, nameSize, nameW), ArfKit.Font.DISPLAY, nameSize, tx, r[1] + pad, BrandPaint.TEXT, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, rowLines(path, rowTextW(l.wide(), l.altW())), BrandPaint.SIZE, 11, tx, r[1] + pad + 13, BrandPaint.MUTED,
                TutorialPaint.Align.LEFT);
        if (l.wide()) {
            ArfKit.text(g, time, ArfKit.Font.DISPLAY, BrandPaint.SIZE, r[0] + r[2] - 8, r[1] + pad + 1, BrandPaint.MUTED,
                    TutorialPaint.Align.RIGHT);
        }
    }

    private static List<FormattedText> nameLines(Path path, int w) {
        return ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.welcome." + path.key()), ArfKit.Font.DISPLAY, ArfKit.BODY, w - 8, 3);
    }

    private static List<FormattedText> bodyLines(Path path, int w) {
        return ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.welcome." + path.key() + ".line"), ArfKit.Font.BODY, ArfKit.CAPTION, w - 12,
                12);
    }

    /** The tallest tile's content at width {@code w}, so every tile shows its whole text (the menu's Start tab). */
    static int tileHeight(int w) {
        int h = 0;
        for (Path path : PATHS) {
            h = Math.max(h, 58 + nameLines(path, w).size() * 12 + 2 + bodyLines(path, w).size() * 11 + 6 + 12 + 4);
        }
        return ArfKit.snap(h);
    }

    /** One choice as a card of the menu's Start tab. */
    static void drawTile(GuiGraphics g, Path path, int[] r, boolean hover, float appear, float t) {
        int x = r[0];
        int y = r[1];
        int w = r[2];
        int h = r[3];
        BrandPaint.row(g, x, y, w, h, path.recommended(), hover);
        if (path.recommended()) {
            Component ribbon = Component.translatable("gui.arffornia.tutorial.welcome.recommended");
            BrandPaint.badge(g, ribbon, x + w - BrandPaint.badgeWidth(ribbon) - 4, y + 4, BrandPaint.GOLD, BrandPaint.ORANGE);
        }
        float cx = x + w / 2f;
        BrandPaint.tile(g, cx - 17, y + 20, 34, path.recommended(), path.icon().get());

        String base = "gui.arffornia.tutorial.welcome." + path.key();
        List<FormattedText> name = nameLines(path, w);
        TutorialPaint.lines(g, name, ArfKit.BODY, 12, cx, y + 58, BrandPaint.TEXT, TutorialPaint.Align.CENTER);
        TutorialPaint.lines(g, bodyLines(path, w), ArfKit.CAPTION, 11, cx, y + 60 + name.size() * 12, BrandPaint.MUTED, TutorialPaint.Align.CENTER);
        Component time = Component.translatable(base + ".time");
        ArfKit.text(g, time, ArfKit.Font.DISPLAY, BrandPaint.SIZE, cx, y + h - 14, path.recommended() ? BrandPaint.ACCENT : BrandPaint.MUTED,
                TutorialPaint.Align.CENTER);
    }

    @Override
    protected boolean fitClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && hovered >= 0) {
            choose(PATHS.get(hovered));
            return true;
        }
        return super.fitClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int index = keyCode - GLFW.GLFW_KEY_1;
        if (index >= 0 && index < PATHS.size()) {
            choose(PATHS.get(index));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void choose(Path path) {
        chosen = true;
        choose(minecraft, path);
    }

    static void choose(Minecraft mc, Path path) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        TutorialClient.request(Request.WELCOME, path.choice());
        path.then().run();
    }

    @Override
    public void removed() {
        if (!chosen) {
            TutorialClient.request(Request.WELCOME, "closed");
            minecraft.getToasts().addToast(new TipToast(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()),
                    Component.translatable("gui.arffornia.tutorial.welcome.closed_tip", KeyText.key(TutorialKeys.MENU.getName())), false));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
