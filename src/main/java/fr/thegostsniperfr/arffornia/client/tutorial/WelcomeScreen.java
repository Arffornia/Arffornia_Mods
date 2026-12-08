package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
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
 * The welcome card of spec 023, once on first join over the spawn view: the tour, the rules on one page, joining a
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

    private static final int TILE_W = 96;
    private static final int GAP = 6;

    private final long openedAt = Util.getMillis();
    private boolean chosen;
    private int hovered = -1;

    public WelcomeScreen() {
        super(Component.translatable("gui.arffornia.tutorial.welcome.title"));
    }

    @Override
    protected void init() {
        fitInit();
    }

    @Override
    protected int naturalWidth() {
        return 424;
    }

    @Override
    protected int naturalHeight() {
        return panelH() + 16;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left(), top(), panelW(), panelH());
    }

    private int panelW() {
        return Math.min(width - 24, 96 * PATHS.size() + GAP * (PATHS.size() - 1) + 28);
    }

    private int panelH() {
        return 78 + tileHeight(tileW()) + 30;
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    private int top() {
        return Math.max(8, (height - panelH()) / 2);
    }

    private int tileW() {
        return (panelW() - 28 - GAP * (PATHS.size() - 1)) / PATHS.size();
    }

    private int[] tile(int i) {
        int w = tileW();
        return new int[] {left() + 14 + i * (w + GAP), top() + 78, w, tileHeight(w)};
    }

    private static List<FormattedText> nameLines(Path path, int w) {
        return ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.welcome." + path.key()), ArfKit.Font.UI, ArfKit.BODY, w - 8, 3);
    }

    private static List<FormattedText> bodyLines(Path path, int w) {
        return ArfKit.wrap(Component.translatable("gui.arffornia.tutorial.welcome." + path.key() + ".line"), ArfKit.Font.BODY, ArfKit.CAPTION, w - 12,
                12);
    }

    /** The tallest tile's content at width {@code w}, so every tile shows its whole text. */
    static int tileHeight(int w) {
        int h = 0;
        for (Path path : PATHS) {
            h = Math.max(h, 56 + nameLines(path, w).size() * 12 + 2 + bodyLines(path, w).size() * 11 + 6 + 12 + 4);
        }
        return ArfKit.snap(h);
    }

    @Override
    protected void fitRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.fitRender(g, mouseX, mouseY, partialTick);
        float t = (Util.getMillis() - openedAt) / 1000f;
        float appear = TutorialPaint.easeOut(t / 0.45f);
        int left = left();
        int top = top();
        int bottom = top + panelH();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, Math.round((1 - appear) * 14), 0);
        TitlePainter.disc(g, width / 2f, top + 30, panelW() * 0.6f, TitlePainter.alpha(0.22f * appear, ArfTokens.ACCENT & 0xFFFFFF),
                TitlePainter.alpha(0, ArfTokens.ACCENT & 0xFFFFFF));
        ArfKit.panel(g, left, top, panelW(), panelH());

        ArfKit.text(g, Component.translatable("gui.arffornia.tutorial.welcome.eyebrow"), ArfKit.Font.LABEL, ArfKit.CAPTION, width / 2f, top + 12,
                ArfTokens.ACCENT_TEXT, TutorialPaint.Align.CENTER);
        ArfKit.text(g, ArfKit.fit(title, ArfKit.Font.DISPLAY, ArfKit.DISPLAY, panelW() - 2 * ArfKit.PAD), ArfKit.Font.DISPLAY, ArfKit.DISPLAY,
                width / 2f, top + 26, ArfTokens.TEXT, TutorialPaint.Align.CENTER);
        Component safe = Component.translatable("gui.arffornia.tutorial.welcome.safe");
        int safeW = ArfKit.snap(ArfKit.width(safe, ArfKit.Font.LABEL, ArfKit.CAPTION) + ArfTokens.SPACE_3);
        ArfKit.badge(g, safe, (int) (width / 2f - safeW / 2f), top + 52, ArfTokens.SECOND);

        hovered = -1;
        for (int i = 0; i < PATHS.size(); i++) {
            int[] r = tile(i);
            float tileAppear = TutorialPaint.easeOut((t - 0.12f - i * 0.07f) / 0.4f);
            boolean hover = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            if (hover) {
                hovered = i;
            }
            pose.pushPose();
            pose.translate(0, Math.round((1 - tileAppear) * 10) - (hover ? 2 : 0), 0);
            drawTile(g, PATHS.get(i), r, hover, tileAppear, t);
            pose.popPose();
        }

        Component escKey = Component.translatable("gui.arffornia.tutorial.welcome.esc");
        Component esc = Component.translatable("gui.arffornia.tutorial.welcome.later", KeyText.key(TutorialKeys.MENU.getName()));
        int capW = ArfKit.keyCapWidth(escKey);
        float escW = ArfKit.width(esc, ArfKit.Font.BODY, ArfKit.CAPTION);
        int x = (int) (width / 2f - (escW + capW + 6) / 2);
        ArfKit.keyCap(g, escKey, x, bottom - 20);
        ArfKit.centredText(g, esc, ArfKit.Font.BODY, ArfKit.CAPTION, x + capW + 6, bottom - 20, 12, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        pose.popPose();
    }

    static void drawTile(GuiGraphics g, Path path, int[] r, boolean hover, float appear, float t) {
        int x = r[0];
        int y = r[1];
        int w = r[2];
        int h = r[3];
        boolean lit = hover || path.recommended();
        ArfKit.card(g, x, y, w, h, hover, path.recommended() ? ArfTokens.ACCENT : 0);
        if (path.recommended()) {
            Component ribbon = Component.translatable("gui.arffornia.tutorial.welcome.recommended");
            int rw = ArfKit.snap(ArfKit.width(ribbon, ArfKit.Font.LABEL, ArfKit.CAPTION) + ArfTokens.SPACE_3);
            ArfKit.badge(g, ribbon, x + w - rw - 4, y + 4, ArfTokens.ACCENT);
        }
        float cx = x + w / 2f;
        float glow = hover ? 1 : path.recommended() ? 0.45f + 0.25f * (float) Math.sin(t * 2.4) : 0;
        TutorialPaint.hexPlate(g, cx, y + 34, 36, lit, glow);
        TutorialPaint.item(g, path.icon().get(), cx, y + 34, 16);

        String base = "gui.arffornia.tutorial.welcome." + path.key();
        List<FormattedText> name = nameLines(path, w);
        TutorialPaint.lines(g, name, ArfKit.BODY, 12, cx, y + 56, ArfTokens.TEXT, TutorialPaint.Align.CENTER);
        TutorialPaint.lines(g, bodyLines(path, w), ArfKit.CAPTION, 11, cx, y + 58 + name.size() * 12, hover ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED,
                TutorialPaint.Align.CENTER);
        Component time = Component.translatable(base + ".time");
        int tw = ArfKit.snap(ArfKit.width(time, ArfKit.Font.LABEL, ArfKit.CAPTION) + ArfTokens.SPACE_3);
        ArfKit.badge(g, time, (int) (cx - tw / 2f), y + h - 16, hover ? ArfTokens.ACCENT : ArfTokens.PLUM_300);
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
